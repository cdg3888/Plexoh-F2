package com.cdgapp.plexoh.karaoke.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class MdxNetAudioProcessor(
    private val session: OrtSession,
    private val env: OrtEnvironment,
    private val shouldStop: () -> Boolean = { false },
    private val onProgress: (Float) -> Unit = {}
) {
    companion object {
        const val N_FFT = 6144
        const val HOP_LENGTH = 1024
        const val DIM_F = 3072 // N_FFT / 2
        const val DIM_T = 256
        const val FFT_SIZE = 6144 // Exact 6144-point FFT matching UVR-MDX-NET model
        const val CHUNK_SAMPLES = (DIM_T - 1) * HOP_LENGTH // 261120 samples per chunk
        private const val BLUESTEIN_M = 16384 // Power of 2 >= 2N - 1
    }

    private val hannWindow = FloatArray(N_FFT) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / N_FFT))).toFloat()
    }

    // Precomputed Bluestein chirp & FFT tables (shared across all ~40k FFT calls)
    private val bluesteinAReal = FloatArray(FFT_SIZE)
    private val bluesteinAImag = FloatArray(FFT_SIZE)
    private val bluesteinBFftReal = FloatArray(BLUESTEIN_M)
    private val bluesteinBFftImag = FloatArray(BLUESTEIN_M)

    // Precomputed radix-2 twiddle tables for BLUESTEIN_M
    private val twiddleStepReal = FloatArray(15)
    private val twiddleStepImagFwd = FloatArray(15)
    private val twiddleStepImagInv = FloatArray(15)

    // Reusable scratch buffers to eliminate ~20GB+ GC churn
    private val fftBuffer = FloatArray(FFT_SIZE)
    private val fftZeroImag = FloatArray(FFT_SIZE)
    private val fftOutReal = FloatArray(FFT_SIZE)
    private val fftOutImag = FloatArray(FFT_SIZE)
    private val fftInReal = FloatArray(FFT_SIZE)
    private val fftInImag = FloatArray(FFT_SIZE)
    private val ifftOutReal = FloatArray(FFT_SIZE)
    private val ifftOutImag = FloatArray(FFT_SIZE)
    private val xReal = FloatArray(BLUESTEIN_M)
    private val xImag = FloatArray(BLUESTEIN_M)
    private val convReal = FloatArray(BLUESTEIN_M)
    private val convImag = FloatArray(BLUESTEIN_M)

    // Reusable STFT/ISTFT & ONNX tensor buffers (1 chunk at a time)
    private val stftFrames = DIM_T
    private val stftRealL = FloatArray(DIM_F * stftFrames)
    private val stftImagL = FloatArray(DIM_F * stftFrames)
    private val stftRealR = FloatArray(DIM_F * stftFrames)
    private val stftImagR = FloatArray(DIM_F * stftFrames)

    private val tensorData = FloatArray(1 * 4 * DIM_F * DIM_T)
    private val outArray = FloatArray(1 * 4 * DIM_F * DIM_T)
    private val outRealL = FloatArray(DIM_F * DIM_T)
    private val outImagL = FloatArray(DIM_F * DIM_T)
    private val outRealR = FloatArray(DIM_F * DIM_T)
    private val outImagR = FloatArray(DIM_F * DIM_T)
    private val istftWeightSum = FloatArray(CHUNK_SAMPLES)
    private val chunkResL = FloatArray(CHUNK_SAMPLES)
    private val chunkResR = FloatArray(CHUNK_SAMPLES)

    init {
        for (k in 0 until FFT_SIZE) {
            val angle = -PI * k * k / FFT_SIZE
            bluesteinAReal[k] = cos(angle).toFloat()
            bluesteinAImag[k] = sin(angle).toFloat()
        }

        val bkReal = FloatArray(BLUESTEIN_M)
        val bkImag = FloatArray(BLUESTEIN_M)
        for (k in 0 until FFT_SIZE) {
            val angle = PI * k * k / FFT_SIZE
            bkReal[k] = cos(angle).toFloat()
            bkImag[k] = sin(angle).toFloat()
        }
        for (k in 1 until FFT_SIZE) {
            bkReal[BLUESTEIN_M - k] = bkReal[k]
            bkImag[BLUESTEIN_M - k] = bkImag[k]
        }

        var len = 2
        var stage = 0
        while (len <= BLUESTEIN_M) {
            val angleFwd = -2.0 * PI / len
            val angleInv = 2.0 * PI / len
            twiddleStepReal[stage] = cos(angleFwd).toFloat()
            twiddleStepImagFwd[stage] = sin(angleFwd).toFloat()
            twiddleStepImagInv[stage] = sin(angleInv).toFloat()
            len = len shl 1
            stage++
        }

        System.arraycopy(bkReal, 0, bluesteinBFftReal, 0, BLUESTEIN_M)
        System.arraycopy(bkImag, 0, bluesteinBFftImag, 0, BLUESTEIN_M)
        fftPowerOfTwo(bluesteinBFftReal, bluesteinBFftImag, BLUESTEIN_M, inverse = false)
    }

    private data class WavHeaderInfo(
        val sampleRate: Int,
        val channels: Int,
        val dataOffset: Long,
        val dataSize: Long
    )

    fun processWav(inputFile: File, outputFile: File) {
        val header = readWavHeader(inputFile)
        val channels = header.channels.coerceAtLeast(1)
        val bytesPerFrame = channels * 2
        val totalSamples = (header.dataSize / bytesPerFrame).toInt().coerceAtLeast(0)
        if (totalSamples == 0) {
            writeEmptyWav(outputFile, header.sampleRate.coerceAtLeast(44100), 2)
            return
        }

        val chunkHop = CHUNK_SAMPLES / 2 // 50% overlap
        val chunkLeft = FloatArray(CHUNK_SAMPLES)
        val chunkRight = FloatArray(CHUNK_SAMPLES)
        val prevTailL = FloatArray(chunkHop)
        val prevTailR = FloatArray(chunkHop)
        var hasPrevTail = false

        val readBuffer = ByteArray(chunkHop * bytesPerFrame)
        val writeBuffer = ByteArray(CHUNK_SAMPLES * 4)

        var totalWrittenBytes = 0L
        var processedSamples = 0

        BufferedInputStream(FileInputStream(inputFile), 65536).use { input ->
            skipFully(input, header.dataOffset)

            BufferedOutputStream(FileOutputStream(outputFile), 65536).use { output ->
                // Write 44-byte placeholder WAV header; patched via RandomAccessFile at completion
                output.write(ByteArray(44))

                // Read initial chunkHop into second half slot so loop shifts uniformly
                var carrySamples = readPcmSamples(
                    input = input,
                    byteBuffer = readBuffer,
                    channels = channels,
                    maxSamples = chunkHop,
                    remainingDataBytes = header.dataSize,
                    outLeft = chunkLeft,
                    outRight = chunkRight,
                    destOffset = 0
                )
                var remainingBytes = (header.dataSize - carrySamples.toLong() * bytesPerFrame).coerceAtLeast(0L)

                while (carrySamples > 0) {
                    if (shouldStop()) throw CancellationException("Procesamiento ONNX cancelado")

                    val newSamples = if (remainingBytes > 0L) {
                        val readCount = readPcmSamples(
                            input = input,
                            byteBuffer = readBuffer,
                            channels = channels,
                            maxSamples = chunkHop,
                            remainingDataBytes = remainingBytes,
                            outLeft = chunkLeft,
                            outRight = chunkRight,
                            destOffset = carrySamples
                        )
                        remainingBytes = (remainingBytes - readCount.toLong() * bytesPerFrame).coerceAtLeast(0L)
                        readCount
                    } else {
                        0
                    }

                    val chunkLen = carrySamples + newSamples
                    if (chunkLen < CHUNK_SAMPLES) {
                        chunkLeft.fill(0f, chunkLen, CHUNK_SAMPLES)
                        chunkRight.fill(0f, chunkLen, CHUNK_SAMPLES)
                    }

                    processChunkStereo(chunkLeft, chunkRight)

                    val overlapCount = if (hasPrevTail) minOf(chunkHop, chunkLen) else 0
                    val directStart = overlapCount
                    val writeCount = if (chunkLen < CHUNK_SAMPLES) chunkLen else chunkHop

                    var outByteIdx = 0
                    for (i in 0 until overlapCount) {
                        val lVal = ((prevTailL[i] + chunkResL[i]) * 0.5f).coerceIn(-1.0f, 1.0f)
                        val rVal = ((prevTailR[i] + chunkResR[i]) * 0.5f).coerceIn(-1.0f, 1.0f)
                        val lShort = (lVal * 32767.0f).toInt()
                        val rShort = (rVal * 32767.0f).toInt()
                        writeBuffer[outByteIdx++] = (lShort and 0xFF).toByte()
                        writeBuffer[outByteIdx++] = ((lShort ushr 8) and 0xFF).toByte()
                        writeBuffer[outByteIdx++] = (rShort and 0xFF).toByte()
                        writeBuffer[outByteIdx++] = ((rShort ushr 8) and 0xFF).toByte()
                    }
                    for (i in directStart until writeCount) {
                        val lVal = chunkResL[i].coerceIn(-1.0f, 1.0f)
                        val rVal = chunkResR[i].coerceIn(-1.0f, 1.0f)
                        val lShort = (lVal * 32767.0f).toInt()
                        val rShort = (rVal * 32767.0f).toInt()
                        writeBuffer[outByteIdx++] = (lShort and 0xFF).toByte()
                        writeBuffer[outByteIdx++] = ((lShort ushr 8) and 0xFF).toByte()
                        writeBuffer[outByteIdx++] = (rShort and 0xFF).toByte()
                        writeBuffer[outByteIdx++] = ((rShort ushr 8) and 0xFF).toByte()
                    }

                    output.write(writeBuffer, 0, outByteIdx)
                    totalWrittenBytes += outByteIdx
                    processedSamples += writeCount
                    onProgress((processedSamples.toFloat() / totalSamples.toFloat()).coerceIn(0f, 1f))

                    if (chunkLen < CHUNK_SAMPLES) {
                        break
                    }

                    // Save second half for overlap averaging with next chunk and shift input window
                    System.arraycopy(chunkResL, chunkHop, prevTailL, 0, chunkHop)
                    System.arraycopy(chunkResR, chunkHop, prevTailR, 0, chunkHop)
                    hasPrevTail = true

                    System.arraycopy(chunkLeft, chunkHop, chunkLeft, 0, chunkHop)
                    System.arraycopy(chunkRight, chunkHop, chunkRight, 0, chunkHop)
                    carrySamples = chunkHop
                }
                output.flush()
            }
        }

        patchWavHeader(outputFile, sampleRate = 44100, channels = 2, dataSize = totalWrittenBytes.toInt())
    }

    private fun processChunkStereo(chunkLeft: FloatArray, chunkRight: FloatArray) {
        computeStft(chunkLeft, stftRealL, stftImagL)
        computeStft(chunkRight, stftRealR, stftImagR)

        val planeSize = DIM_F * DIM_T
        tensorData.fill(0f)

        val activeFrames = minOf(stftFrames, DIM_T)
        for (f in 0 until DIM_F) {
            val stftRowOffset = f * stftFrames
            val tensorRowOffset = f * DIM_T
            for (t in 0 until activeFrames) {
                val srcIdx = stftRowOffset + t
                val dstIdx = tensorRowOffset + t
                tensorData[0 * planeSize + dstIdx] = stftRealL[srcIdx]
                tensorData[1 * planeSize + dstIdx] = stftImagL[srcIdx]
                tensorData[2 * planeSize + dstIdx] = stftRealR[srcIdx]
                tensorData[3 * planeSize + dstIdx] = stftImagR[srcIdx]
            }
        }

        if (shouldStop()) throw CancellationException("Procesamiento ONNX cancelado")
        val shape = longArrayOf(1, 4, DIM_F.toLong(), DIM_T.toLong())
        val floatBuffer = FloatBuffer.wrap(tensorData)

        OnnxTensor.createTensor(env, floatBuffer, shape).use { inputTensor ->
            val inputs = mapOf(session.inputNames.iterator().next() to inputTensor)
            session.run(inputs).use { result ->
                val outputTensor = result.get(0) as OnnxTensor
                val outputBuffer = outputTensor.floatBuffer
                outputBuffer.rewind()

                val count = minOf(outputBuffer.remaining(), outArray.size)
                outputBuffer.get(outArray, 0, count)

                System.arraycopy(outArray, 0 * planeSize, outRealL, 0, planeSize)
                System.arraycopy(outArray, 1 * planeSize, outImagL, 0, planeSize)
                System.arraycopy(outArray, 2 * planeSize, outRealR, 0, planeSize)
                System.arraycopy(outArray, 3 * planeSize, outImagR, 0, planeSize)
            }
        }

        if (shouldStop()) throw CancellationException("Procesamiento ONNX cancelado")
        computeIstft(outRealL, outImagL, chunkResL)
        computeIstft(outRealR, outImagR, chunkResR)
    }

    private fun computeStft(samples: FloatArray, outReal: FloatArray, outImag: FloatArray) {
        // The MDX-Net input expects DIM_T centered STFT frames. Centering the
        // window (with zero-padding at the boundaries) yields exactly DIM_T
        // frames for CHUNK_SAMPLES = (DIM_T - 1) * HOP_LENGTH.
        for (t in 0 until DIM_T) {
            val frameStart = t * HOP_LENGTH - N_FFT / 2
            fftBuffer.fill(0f)
            for (i in 0 until N_FFT) {
                val sampleIndex = frameStart + i
                if (sampleIndex in samples.indices) {
                    fftBuffer[i] = samples[sampleIndex] * hannWindow[i]
                }
            }
            fftZeroImag.fill(0f)
            radix2Fft(fftBuffer, fftZeroImag, fftOutReal, fftOutImag)

            for (f in 0 until DIM_F) {
                val idx = f * DIM_T + t
                outReal[idx] = fftOutReal[f]
                outImag[idx] = fftOutImag[f]
            }
        }
    }

    private fun computeIstft(real: FloatArray, imag: FloatArray, output: FloatArray) {
        val targetSize = output.size
        output.fill(0f)
        istftWeightSum.fill(0f)

        for (t in 0 until DIM_T) {
            fftInReal.fill(0f)
            fftInImag.fill(0f)

            for (f in 0 until DIM_F) {
                val idx = f * DIM_T + t
                val r = real[idx]
                val im = imag[idx]
                fftInReal[f] = r
                fftInImag[f] = im
                if (f > 0 && f < FFT_SIZE / 2) {
                    fftInReal[FFT_SIZE - f] = r
                    fftInImag[FFT_SIZE - f] = -im
                }
            }

            // Inverse FFT via conjugation, preserving the model's 6144-point grid.
            for (k in 0 until FFT_SIZE) {
                fftInImag[k] = -fftInImag[k]
            }

            radix2Fft(fftInReal, fftInImag, ifftOutReal, ifftOutImag)
            val scale = 1.0f / FFT_SIZE
            val frameStart = t * HOP_LENGTH - N_FFT / 2

            // Centered inverse STFT: discard the padded samples outside this chunk.
            for (i in 0 until N_FFT) {
                val outputIndex = frameStart + i
                if (outputIndex in 0 until targetSize) {
                    val window = hannWindow[i]
                    output[outputIndex] += ifftOutReal[i] * scale * window
                    istftWeightSum[outputIndex] += window * window
                }
            }
        }

        for (i in 0 until targetSize) {
            val weight = istftWeightSum[i]
            if (weight > 1e-8f) {
                output[i] /= weight
            }
        }
    }

    private fun radix2Fft(inReal: FloatArray, inImag: FloatArray, outReal: FloatArray, outImag: FloatArray) {
        val n = FFT_SIZE
        val m = BLUESTEIN_M

        xReal.fill(0f)
        xImag.fill(0f)
        for (i in 0 until n) {
            xReal[i] = inReal[i] * bluesteinAReal[i] - inImag[i] * bluesteinAImag[i]
            xImag[i] = inReal[i] * bluesteinAImag[i] + inImag[i] * bluesteinAReal[i]
        }

        fftPowerOfTwo(xReal, xImag, m, inverse = false)

        for (i in 0 until m) {
            val xr = xReal[i]
            val xi = xImag[i]
            val br = bluesteinBFftReal[i]
            val bi = bluesteinBFftImag[i]
            convReal[i] = xr * br - xi * bi
            convImag[i] = xr * bi + xi * br
        }
        fftPowerOfTwo(convReal, convImag, m, inverse = true)

        val scale = 1.0f / m
        for (i in 0 until n) {
            val cr = convReal[i] * scale
            val ci = convImag[i] * scale
            outReal[i] = cr * bluesteinAReal[i] - ci * bluesteinAImag[i]
            outImag[i] = cr * bluesteinAImag[i] + ci * bluesteinAReal[i]
        }
    }

    private fun fftPowerOfTwo(re: FloatArray, im: FloatArray, n: Int, inverse: Boolean) {
        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
            var k = n shr 1
            while (k <= j) {
                j -= k
                k = k shr 1
            }
            j += k
        }

        var len = 2
        var stage = 0
        while (len <= n) {
            val wstepR = twiddleStepReal[stage]
            val wstepI = if (inverse) twiddleStepImagInv[stage] else twiddleStepImagFwd[stage]
            val halfLen = len shr 1
            var i = 0
            while (i < n) {
                var wR = 1.0f
                var wI = 0.0f
                for (k in 0 until halfLen) {
                    val pos = i + k
                    val match = pos + halfLen
                    val uR = re[pos]
                    val uI = im[pos]
                    val vR = re[match] * wR - im[match] * wI
                    val vI = re[match] * wI + im[match] * wR

                    re[pos] = uR + vR
                    im[pos] = uI + vI
                    re[match] = uR - vR
                    im[match] = uI - vI

                    val nextWR = wR * wstepR - wI * wstepI
                    val nextWI = wR * wstepI + wI * wstepR
                    wR = nextWR
                    wI = nextWI
                }
                i += len
            }
            len = len shl 1
            stage++
        }
    }

    private fun readWavHeader(file: File): WavHeaderInfo {
        RandomAccessFile(file, "r").use { raf ->
            val fileLength = raf.length()
            val headerProbeSize = minOf(fileLength, 4096L).toInt()
            val probe = ByteArray(headerProbeSize)
            raf.readFully(probe)
            val bb = ByteBuffer.wrap(probe).order(ByteOrder.LITTLE_ENDIAN)

            var sampleRate = 44100
            var channels = 2
            if (headerProbeSize >= 38) {
                channels = bb.getShort(22).toInt().coerceAtLeast(1)
                sampleRate = bb.getInt(24).coerceAtLeast(8000)
            }

            var dataOffset = 44L
            var dataSize = (fileLength - 44L).coerceAtLeast(0L)
            var pos = 12L
            while (pos + 8L <= fileLength) {
                raf.seek(pos)
                val chunkHeader = ByteArray(8)
                raf.readFully(chunkHeader)
                val chBb = ByteBuffer.wrap(chunkHeader).order(ByteOrder.LITTLE_ENDIAN)
                val chunkId = chBb.getInt(0)
                val chunkSize = chBb.getInt(4).toLong() and 0xFFFFFFFFL
                if (chunkId == 0x61746164) { // "data"
                    dataOffset = pos + 8L
                    dataSize = minOf(chunkSize, (fileLength - dataOffset).coerceAtLeast(0L))
                    break
                }
                pos += 8L + chunkSize
            }
            return WavHeaderInfo(sampleRate, channels, dataOffset, dataSize)
        }
    }

    private fun skipFully(input: BufferedInputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (input.read() == -1) break
                remaining--
            }
        }
    }

    private fun readPcmSamples(
        input: BufferedInputStream,
        byteBuffer: ByteArray,
        channels: Int,
        maxSamples: Int,
        remainingDataBytes: Long,
        outLeft: FloatArray,
        outRight: FloatArray,
        destOffset: Int
    ): Int {
        val bytesPerFrame = channels * 2
        val targetBytes = minOf(maxSamples.toLong() * bytesPerFrame, remainingDataBytes).toInt()
        if (targetBytes <= 0) return 0

        var bytesRead = 0
        while (bytesRead < targetBytes) {
            val n = input.read(byteBuffer, bytesRead, targetBytes - bytesRead)
            if (n <= 0) break
            bytesRead += n
        }

        val framesRead = bytesRead / bytesPerFrame
        for (i in 0 until framesRead) {
            val base = i * bytesPerFrame
            val lRaw = ((byteBuffer[base + 1].toInt() shl 8) or (byteBuffer[base].toInt() and 0xFF)).toShort()
            val rRaw = if (channels >= 2) {
                ((byteBuffer[base + 3].toInt() shl 8) or (byteBuffer[base + 2].toInt() and 0xFF)).toShort()
            } else {
                lRaw
            }
            outLeft[destOffset + i] = lRaw / 32768.0f
            outRight[destOffset + i] = rRaw / 32768.0f
        }
        return framesRead
    }

    private fun patchWavHeader(file: File, sampleRate: Int, channels: Int, dataSize: Int) {
        val byteRate = sampleRate * channels * 2
        val totalSize = 36 + dataSize
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(totalSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1.toShort())
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * 2).toShort())
        header.putShort(16.toShort())
        header.put("data".toByteArray())
        header.putInt(dataSize)

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header.array())
        }
    }

    private fun writeEmptyWav(file: File, sampleRate: Int, channels: Int) {
        FileOutputStream(file).use { it.write(ByteArray(44)) }
        patchWavHeader(file, sampleRate, channels, 0)
    }
}
