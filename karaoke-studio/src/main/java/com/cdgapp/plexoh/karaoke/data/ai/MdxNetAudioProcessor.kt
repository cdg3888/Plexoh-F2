package com.cdgapp.plexoh.karaoke.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.ByteBuffer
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
        const val FFT_SIZE = 6144 // Exact 6144-point FFT matching UVR-MDX-NET model
        const val CHUNK_SAMPLES = (DIM_T - 1) * HOP_LENGTH // 261120 samples per chunk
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
            val chunkLeft = FloatArray(CHUNK_SAMPLES)
            val chunkRight = FloatArray(CHUNK_SAMPLES)
            for (i in 0 until chunkLen) {
                chunkLeft[i] = left[startSample + i]
                chunkRight[i] = right[startSample + i]
            }

            val (processedLeft, processedRight) = processChunkStereo(chunkLeft, chunkRight)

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

    private fun processChunkStereo(chunkLeft: FloatArray, chunkRight: FloatArray): Pair<FloatArray, FloatArray> {
        val (realL, imagL) = computeStft(chunkLeft)
        val (realR, imagR) = computeStft(chunkRight)

        val planeSize = DIM_F * DIM_T
        val tensorData = FloatArray(1 * 4 * planeSize)

        for (f in 0 until DIM_F) {
            for (t in 0 until DIM_T) {
                val rL = if (f < realL.size && t < realL[f].size) realL[f][t] else 0.0f
                val iL = if (f < imagL.size && t < imagL[f].size) imagL[f][t] else 0.0f
                val rR = if (f < realR.size && t < realR[f].size) realR[f][t] else 0.0f
                val iR = if (f < imagR.size && t < imagR[f].size) imagR[f][t] else 0.0f

                val index = f * DIM_T + t
                tensorData[0 * planeSize + index] = rL
                tensorData[1 * planeSize + index] = iL
                tensorData[2 * planeSize + index] = rR
                tensorData[3 * planeSize + index] = iR
            }
        }

        val shape = longArrayOf(1, 4, DIM_F.toLong(), DIM_T.toLong())
        val floatBuffer = FloatBuffer.wrap(tensorData)

        val outRealL = Array(DIM_F) { FloatArray(DIM_T) }
        val outImagL = Array(DIM_F) { FloatArray(DIM_T) }
        val outRealR = Array(DIM_F) { FloatArray(DIM_T) }
        val outImagR = Array(DIM_F) { FloatArray(DIM_T) }

        OnnxTensor.createTensor(env, floatBuffer, shape).use { inputTensor ->
            val inputs = mapOf(session.inputNames.iterator().next() to inputTensor)
            session.run(inputs).use { result ->
                val outputTensor = result.get(0) as OnnxTensor
                val outputBuffer = outputTensor.floatBuffer
                outputBuffer.rewind()

                val outArray = FloatArray(outputBuffer.remaining())
                outputBuffer.get(outArray)

                for (f in 0 until DIM_F) {
                    for (t in 0 until DIM_T) {
                        val index = f * DIM_T + t
                        if (index < outArray.size) {
                            val rLVal = outArray[0 * planeSize + index]
                            val iLVal = outArray[1 * planeSize + index]
                            val rRVal = outArray[2 * planeSize + index]
                            val iRVal = outArray[3 * planeSize + index]

                            outRealL[f][t] = rLVal
                            outImagL[f][t] = iLVal
                            outRealR[f][t] = rRVal
                            outImagR[f][t] = iRVal
                        }
                    }
                }
            }
        }

        val resL = computeIstft(outRealL, outImagL, chunkLeft.size)
        val resR = computeIstft(outRealR, outImagR, chunkRight.size)
        return resL to resR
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

            for (k in 0 until FFT_SIZE) {
                fftInImag[k] = -fftInImag[k]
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
        val n = FFT_SIZE // 6144
        val m = 16384 // Power of 2 >= 2N - 1 for Bluestein's algorithm

        val aReal = FloatArray(n)
        val aImag = FloatArray(n)
        for (k in 0 until n) {
            val angle = (-PI * k * k / n).toFloat()
            aReal[k] = cos(angle.toDouble()).toFloat()
            aImag[k] = sin(angle.toDouble()).toFloat()
        }

        val bkReal = FloatArray(m)
        val bkImag = FloatArray(m)
        for (k in 0 until n) {
            val angle = (PI * k * k / n).toFloat()
            bkReal[k] = cos(angle.toDouble()).toFloat()
            bkImag[k] = sin(angle.toDouble()).toFloat()
        }
        for (k in 1 until n) {
            bkReal[m - k] = bkReal[k]
            bkImag[m - k] = bkImag[k]
        }

        val xReal = FloatArray(m)
        val xImag = FloatArray(m)
        for (i in 0 until n) {
            xReal[i] = inReal[i] * aReal[i] - inImag[i] * aImag[i]
            xImag[i] = inReal[i] * aImag[i] + inImag[i] * aReal[i]
        }

        val bReal = FloatArray(m)
        val bImag = FloatArray(m)
        System.arraycopy(bkReal, 0, bReal, 0, m)
        System.arraycopy(bkImag, 0, bImag, 0, m)

        fftPowerOfTwo(xReal, xImag, m, false)
        fftPowerOfTwo(bReal, bImag, m, false)

        val convReal = FloatArray(m)
        val convImag = FloatArray(m)
        for (i in 0 until m) {
            convReal[i] = xReal[i] * bReal[i] - xImag[i] * bImag[i]
            convImag[i] = xReal[i] * bImag[i] + xImag[i] * bReal[i]
        }
        fftPowerOfTwo(convReal, convImag, m, true)

        for (i in 0 until n) {
            val scale = 1.0f / m
            val cr = convReal[i] * scale
            val ci = convImag[i] * scale
            outReal[i] = cr * aReal[i] - ci * aImag[i]
            outImag[i] = cr * aImag[i] + ci * aReal[i]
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
        while (len <= n) {
            val angle = (if (inverse) 2.0 * PI else -2.0 * PI) / len
            val wstepR = cos(angle).toFloat()
            val wstepI = sin(angle).toFloat()
            var i = 0
            while (i < n) {
                var wR = 1.0f
                var wI = 0.0f
                for (k in 0 until (len shr 1)) {
                    val pos = i + k
                    val match = pos + (len shr 1)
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
        }
    }

    private fun readWavPcm16(file: File): Triple<Int, Int, ShortArray> {
        val bytes = file.readBytes()
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        var sampleRate = 44100
        var channels = 2
        var dataOffset = 44
        var dataSize = bytes.size - 44

        if (bytes.size > 12) {
            var pos = 12
            while (pos < bytes.size - 8) {
                val chunkId = bb.getInt(pos)
                val chunkSize = bb.getInt(pos + 4)
                if (chunkId == 0x61746164) { // "data"
                    dataOffset = pos + 8
                    dataSize = chunkSize
                    break
                }
                pos += 8 + chunkSize
            }
        }

        if (bytes.size >= 38) {
            channels = bb.getShort(22).toInt()
            sampleRate = bb.getInt(24)
        }

        val numShorts = dataSize / 2
        val pcm = ShortArray(numShorts)
        bb.position(dataOffset)
        for (i in 0 until numShorts) {
            if (bb.remaining() >= 2) {
                pcm[i] = bb.short
            }
        }
        return Triple(sampleRate, channels, pcm)
    }

    private fun writeWavPcm16(file: File, sampleRate: Int, channels: Int, pcm: ShortArray) {
        val byteRate = sampleRate * channels * 2
        val dataSize = pcm.size * 2
        val totalSize = 36 + dataSize
        val bb = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)

        bb.put("RIFF".toByteArray())
        bb.putInt(totalSize)
        bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray())
        bb.putInt(16)
        bb.putShort(1.toShort())
        bb.putShort(channels.toShort())
        bb.putInt(sampleRate)
        bb.putInt(byteRate)
        bb.putShort((channels * 2).toShort())
        bb.putShort(16.toShort())
        bb.put("data".toByteArray())
        bb.putInt(dataSize)

        for (s in pcm) {
            bb.putShort(s)
        }

        file.writeBytes(bb.array())
    }
}
