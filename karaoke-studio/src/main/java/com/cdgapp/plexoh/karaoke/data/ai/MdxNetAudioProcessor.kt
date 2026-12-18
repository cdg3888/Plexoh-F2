package com.cdgapp.plexoh.karaoke.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.sin

class MdxNetAudioProcessor(
    private val session: OrtSession,
    private val env: OrtEnvironment
) {
    companion object {
        const val N_FFT = 6144
        const val HOP_LENGTH = 1024
        const val DIM_F = 3072 // N_FFT / 2
        const val DIM_T = 256
        const val FFT_SIZE = 8192 // Power of 2 for Radix-2 FFT >= N_FFT
        const val CHUNK_SAMPLES = (DIM_T - 1) * HOP_LENGTH // 255 * 1024 = 261120 samples per chunk
    }

    private val hannWindow = FloatArray(N_FFT) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / N_FFT))).toFloat()
    }

    fun processWav(inputFile: File, outputFile: File) {
        val (sampleRate, channels, pcmData) = readWavPcm16(inputFile)
        val left = FloatArray(pcmData.size / 2)
        val right = FloatArray(pcmData.size / 2)
        for (i in left.indices) {
            left[i] = pcmData[2 * i] / 32768.0f
            right[i] = pcmData[2 * i + 1] / 32768.0f
        }

        val totalSamples = left.size
        val outLeft = FloatArray(totalSamples)
        val outRight = FloatArray(totalSamples)
        val outWeights = FloatArray(totalSamples)

        val chunkHop = CHUNK_SAMPLES / 2 // 50% overlap
        var startSample = 0

        while (startSample < totalSamples) {
            val endSample = minOf(startSample + CHUNK_SAMPLES, totalSamples)
            val chunkLen = endSample - startSample
            val chunkLeft = left.copyOfRange(startSample, endSample)
            val chunkRight = right.copyOfRange(startSample, endSample)

            val processedLeft = processChunkChannel(chunkLeft, true)
            val processedRight = processChunkChannel(chunkRight, false)

            for (i in 0 until minOf(chunkLen, processedLeft.size)) {
                val idx = startSample + i
                val weight = 1.0f
                outLeft[idx] += processedLeft[i] * weight
                outRight[idx] += processedRight[i] * weight
                outWeights[idx] += weight
            }

            if (chunkLen < CHUNK_SAMPLES) break
            startSample += chunkHop
        }

        val finalPcm = ShortArray(totalSamples * 2)
        for (i in 0 until totalSamples) {
            val w = if (outWeights[i] > 0.0001f) outWeights[i] else 1.0f
            val lVal = (outLeft[i] / w).coerceIn(-1.0f, 1.0f)
            val rVal = (outRight[i] / w).coerceIn(-1.0f, 1.0f)
            finalPcm[2 * i] = (lVal * 32767.0f).toInt().toShort()
            finalPcm[2 * i + 1] = (rVal * 32767.0f).toInt().toShort()
        }

        writeWavPcm16(outputFile, 44100, 2, finalPcm)
    }

    private fun processChunkChannel(channelSamples: FloatArray, isLeftChannel: Boolean): FloatArray {
        val stftResult = computeStft(channelSamples)
        val realLeft = stftResult.first
        val imagLeft = stftResult.second

        val tensorData = FloatArray(1 * 4 * DIM_F * DIM_T)
        for (f in 0 until DIM_F) {
            for (t in 0 until DIM_T) {
                val rVal = if (f < realLeft.size && t < realLeft[f].size) realLeft[f][t] else 0.0f
                val iVal = if (f < imagLeft.size && t < imagLeft[f].size) imagLeft[f][t] else 0.0f

                tensorData[0 * (4 * DIM_F * DIM_T) + 0 * (DIM_F * DIM_T) + f * DIM_T + t] = rVal
                tensorData[0 * (4 * DIM_F * DIM_T) + 1 * (DIM_F * DIM_T) + f * DIM_T + t] = iVal
                tensorData[0 * (4 * DIM_F * DIM_T) + 2 * (DIM_F * DIM_T) + f * DIM_T + t] = rVal
                tensorData[0 * (4 * DIM_F * DIM_T) + 3 * (DIM_F * DIM_T) + f * DIM_T + t] = iVal
            }
        }

        val shape = longArrayOf(1, 4, DIM_F.toLong(), DIM_T.toLong())
        val floatBuffer = FloatBuffer.wrap(tensorData)

        val outReal = Array(DIM_F) { FloatArray(DIM_T) }
        val outImag = Array(DIM_F) { FloatArray(DIM_T) }

        OnnxTensor.createTensor(env, floatBuffer, shape).use { inputTensor ->
            val inputs = mapOf(session.inputNames.iterator().next() to inputTensor)
            session.run(inputs).use { result ->
                val outputTensor = result.get(0) as OnnxTensor
                val outputBuffer = outputTensor.floatBuffer
                outputBuffer.rewind()

                for (f in 0 until DIM_F) {
                    for (t in 0 until DIM_T) {
                        val rOut = outputBuffer.get()
                        val iOut = outputBuffer.get()
                        outputBuffer.get()
                        outputBuffer.get()

                        outReal[f][t] = rOut
                        outImag[f][t] = iOut
                    }
                }
            }
        }

        return computeIstft(outReal, outImag, channelSamples.size)
    }

    private fun computeStft(samples: FloatArray): Pair<Array<FloatArray>, Array<FloatArray>> {
        val numFrames = ((samples.size - N_FFT) / HOP_LENGTH + 1).coerceAtLeast(1)
        val real = Array(DIM_F) { FloatArray(numFrames) }
        val imag = Array(DIM_F) { FloatArray(numFrames) }

        val fftBuffer = FloatArray(FFT_SIZE)
        val fftOutReal = FloatArray(FFT_SIZE)
        val fftOutImag = FloatArray(FFT_SIZE)

        for (t in 0 until numFrames) {
            val start = t * HOP_LENGTH
            fftBuffer.fill(0f)
            for (i in 0 until N_FFT) {
                if (start + i < samples.size) {
                    fftBuffer[i] = samples[start + i] * hannWindow[i]
                }
            }
            radix2Fft(fftBuffer, FloatArray(FFT_SIZE), fftOutReal, fftOutImag)

            for (f in 0 until DIM_F) {
                if (t < numFrames) {
                    real[f][t] = fftOutReal[f]
                    imag[f][t] = fftOutImag[f]
                }
            }
        }
        return real to imag
    }

    private fun computeIstft(real: Array<FloatArray>, imag: Array<FloatArray>, targetSize: Int): FloatArray {
        val numFrames = if (real.isNotEmpty() && real[0].isNotEmpty()) real[0].size else 1
        val output = FloatArray(targetSize)
        val weightSum = FloatArray(targetSize)

        val fftInReal = FloatArray(FFT_SIZE)
        val fftInImag = FloatArray(FFT_SIZE)
        val ifftOutReal = FloatArray(FFT_SIZE)
        val ifftOutImag = FloatArray(FFT_SIZE)

        for (t in 0 until numFrames) {
            fftInReal.fill(0f)
            fftInImag.fill(0f)

            for (f in 0 until minOf(DIM_F, real.size)) {
                if (t < real[f].size) {
                    fftInReal[f] = real[f][t]
                    fftInImag[f] = imag[f][t]
                    if (f > 0 && f < FFT_SIZE / 2) {
                        fftInReal[FFT_SIZE - f] = real[f][t]
                        fftInImag[FFT_SIZE - f] = -imag[f][t]
                    }
                }
            }

            radix2Fft(fftInReal, fftInImag, ifftOutReal, ifftOutImag)
            val scale = 1.0f / FFT_SIZE
            val start = t * HOP_LENGTH

            for (i in 0 until N_FFT) {
                if (start + i < targetSize) {
                    val sample = ifftOutReal[i] * scale * hannWindow[i]
                    output[start + i] += sample
                    weightSum[start + i] += hannWindow[i] * hannWindow[i]
                }
            }
        }

        for (i in 0 until targetSize) {
            if (weightSum[i] > 1e-8f) {
                output[i] /= weightSum[i]
            }
        }
        return output
    }

    private fun radix2Fft(inReal: FloatArray, inImag: FloatArray, outReal: FloatArray, outImag: FloatArray) {
        val n = FFT_SIZE
        System.arraycopy(inReal, 0, outReal, 0, n)
        System.arraycopy(inImag, 0, outImag, 0, n)

        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                val tempR = outReal[i]; outReal[i] = outReal[j]; outReal[j] = tempR
                val tempI = outImag[i]; outImag[i] = outImag[j]; outImag[j] = tempI
            }
            var k = n shr 1
            while (k <= j) {
                j -= k
                k = k shr 1
            }
            j += k
        }

        var len = 2
        while (len <= n) {
            val ang = (-2.0 * PI / len).toFloat()
            val wStepR = cos(ang.toDouble()).toFloat()
            val wStepI = sin(ang.toDouble()).toFloat()
            var i = 0
            while (i < n) {
                var wR = 1.0f
                var wI = 0.0f
                for (k in 0 until (len shr 1)) {
                    val pos = i + k
                    val match = pos + (len shr 1)
                    val uR = outReal[pos]
                    val uI = outImag[pos]
                    val vR = outReal[match] * wR - outImag[match] * wI
                    val vI = outReal[match] * wI + outImag[match] * wR

                    outReal[pos] = uR + vR
                    outImag[pos] = uI + vI
                    outReal[match] = uR - vR
                    outImag[match] = uI - vI

                    val nextWR = wR * wStepR - wI * wStepI
                    val nextWI = wR * wStepI + wI * wStepR
                    wR = nextWR
                    wI = nextWI
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun readWavPcm16(file: File): Triple<Int, Int, ShortArray> {
        RandomAccessFile(file, "r").use { raf ->
            raf.order(ByteOrder.LITTLE_ENDIAN)
            raf.seek(24)
            val sampleRate = raf.readInt()
            raf.seek(34)
            val bitsPerSample = raf.readShort().toInt()
            raf.seek(22)
            val channels = raf.readShort().toInt()

            raf.seek(12)
            var dataSize = 0L
            var dataOffset = 0L
            while (raf.filePointer < raf.length()) {
                val chunkId = raf.readInt()
                val chunkSize = raf.readInt().toLong() and 0xFFFFFFFFL
                if (chunkId == 0x64617461) { // "data"
                    dataSize = chunkSize
                    dataOffset = raf.filePointer
                    break
                }
                raf.seek(raf.filePointer + chunkSize)
            }

            if (dataOffset == 0L) {
                dataOffset = 44L
                dataSize = raf.length() - 44L
            }

            raf.seek(dataOffset)
            val numShorts = (dataSize / 2).toInt()
            val pcm = ShortArray(numShorts)
            for (i in 0 until numShorts) {
                pcm[i] = raf.readShort()
            }
            return Triple(sampleRate, channels, pcm)
        }
    }

    private fun writeWavPcm16(file: File, sampleRate: Int, channels: Int, pcm: ShortArray) {
        val byteRate = sampleRate * channels * 2
        val dataSize = pcm.size * 2
        val totalSize = 36 + dataSize

        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            raf.order(ByteOrder.LITTLE_ENDIAN)
            raf.writeBytes("RIFF")
            raf.writeInt(totalSize)
            raf.writeBytes("WAVE")
            raf.writeBytes("fmt ")
            raf.writeInt(16)
            raf.writeShort(1)
            raf.writeShort(channels.toShort().toInt())
            raf.writeInt(sampleRate)
            raf.writeInt(byteRate)
            raf.writeShort((channels * 2).toShort().toInt())
            raf.writeShort(16)
            raf.writeBytes("data")
            raf.writeInt(dataSize)
            for (s in pcm) {
                raf.writeShort(s.toInt())
            }
        }
    }
}
