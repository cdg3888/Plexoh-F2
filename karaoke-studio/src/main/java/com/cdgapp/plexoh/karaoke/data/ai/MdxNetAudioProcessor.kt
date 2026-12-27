package com.cdgapp.plexoh.karaoke.data.ai

import android.os.Build
import android.os.Debug
import android.os.SystemClock
import android.util.Log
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
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

class MdxNetAudioProcessor(
    private val session: OrtSession,
    private val env: OrtEnvironment,
    private val shouldStop: () -> Boolean = { false },
    private val onProgress: (Float) -> Unit = {},
    private val diagnosticFile: File? = null,
    private val diagnosticInfo: String = "",
    private val nFft: Int = N_FFT,
    private val hopLength: Int = HOP_LENGTH,
    private val dimF: Int = DIM_F,
    private val dimT: Int = DIM_T,
    private val overlapRatio: Float = 0.5f
) {
    companion object {
        private const val TAG = "MdxNetAudioProcessor"
        private const val MIB = 1024L * 1024L
        const val N_FFT = 6144
        const val HOP_LENGTH = 1024
        const val DIM_F = 3072 // N_FFT / 2
        const val DIM_T = 256
        const val FFT_SIZE = 6144 // Exact 6144-point FFT matching UVR-MDX-NET model
        const val CHUNK_SAMPLES = (DIM_T - 1) * HOP_LENGTH // 261120 samples per chunk
    }

    private val fftSize = nFft
    private val chunkSamples = (dimT - 1) * hopLength
    private val chunkStepSamples = (chunkSamples * (1f - overlapRatio)).roundToInt()
        .coerceIn(1, chunkSamples)
    private val overlapSamples = chunkSamples - chunkStepSamples

    private val hannWindow = FloatArray(nFft) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / nFft))).toFloat()
    }

    // 6144 = 3 * 2048. Mixed-radix avoids Bluestein's 16384-point convolutions.
    private val fftSizeRadix2 = if (fftSize % 3 == 0) fftSize / 3 else fftSize
    private val fftTwiddleReal = FloatArray(fftSize)
    private val fftTwiddleImag = FloatArray(fftSize)
    private val twiddleStepReal = FloatArray(13)
    private val twiddleStepImagFwd = FloatArray(13)
    private val twiddleStepImagInv = FloatArray(13)
    private val fftPart0Real = FloatArray(fftSizeRadix2)
    private val fftPart0Imag = FloatArray(fftSizeRadix2)
    private val fftPart1Real = FloatArray(fftSizeRadix2)
    private val fftPart1Imag = FloatArray(fftSizeRadix2)
    private val fftPart2Real = FloatArray(fftSizeRadix2)
    private val fftPart2Imag = FloatArray(fftSizeRadix2)

    // Reusable scratch buffers to eliminate ~20GB+ GC churn
    private val fftBuffer = FloatArray(fftSize)
    private val fftZeroImag = FloatArray(fftSize)
    private val fftOutReal = FloatArray(fftSize)
    private val fftOutImag = FloatArray(fftSize)
    private val fftInReal = FloatArray(fftSize)
    private val fftInImag = FloatArray(fftSize)
    private val ifftOutReal = FloatArray(fftSize)
    private val ifftOutImag = FloatArray(fftSize)

    // Reusable STFT/ISTFT & ONNX tensor buffers (1 chunk at a time)
    private val stftFrames = dimT
    private val stftRealL = FloatArray(dimF * stftFrames)
    private val stftImagL = FloatArray(dimF * stftFrames)
    private val stftRealR = FloatArray(dimF * stftFrames)
    private val stftImagR = FloatArray(dimF * stftFrames)

    // Reusable direct buffer avoids keeping the 12 MiB input tensor in the Java heap.
    // Every tensor element is overwritten before each inference call.
    private val tensorData = ByteBuffer
        .allocateDirect(4 * 4 * dimF * dimT)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    private var nativeHeapPeakBytes = 0L
    private val outRealL = FloatArray(dimF * dimT)
    private val outImagL = FloatArray(dimF * dimT)
    private val outRealR = FloatArray(dimF * dimT)
    private val outImagR = FloatArray(dimF * dimT)
    @Volatile private var activeDiagnosticFile: File? = null
    private val diagnosticTotals = longArrayOf(0L, 0L, 0L)
    private var diagnosticChunkCount = 0
    private val istftWeightSum = FloatArray(chunkSamples)
    private val chunkResL = FloatArray(chunkSamples)
    private val chunkResR = FloatArray(chunkSamples)

    init {
        require(nFft > 0 && nFft % 2 == 0 && dimF == nFft / 2) {
            "Dimensiones MDX incompatibles: n_fft=$nFft dim_f=$dimF"
        }
        require(dimT > 1 && hopLength > 0) { "dim_t y hop_length deben ser positivos" }
        require(overlapRatio == 0.25f || overlapRatio == 0.5f) {
            "Solapamiento no soportado: $overlapRatio"
        }
        require(fftSize % 3 == 0 || Integer.bitCount(fftSize) == 1) {
            "FFT no soportada por el motor: $fftSize"
        }
        for (k in 0 until fftSize) {
            val angle = -2.0 * PI * k / fftSize
            fftTwiddleReal[k] = cos(angle).toFloat()
            fftTwiddleImag[k] = sin(angle).toFloat()
        }

        var len = 2
        var stage = 0
        while (len <= fftSizeRadix2) {
            val angleFwd = -2.0 * PI / len
            val angleInv = 2.0 * PI / len
            twiddleStepReal[stage] = cos(angleFwd).toFloat()
            twiddleStepImagFwd[stage] = sin(angleFwd).toFloat()
            twiddleStepImagInv[stage] = sin(angleInv).toFloat()
            len = len shl 1
            stage++
        }
    }

    private data class WavHeaderInfo(
        val sampleRate: Int,
        val channels: Int,
        val dataOffset: Long,
        val dataSize: Long
    )

    fun processWav(inputFile: File, outputFile: File) {
        val startedAt = SystemClock.elapsedRealtime()
        activeDiagnosticFile = diagnosticFile
        diagnosticTotals.fill(0L)
        diagnosticChunkCount = 0
        nativeHeapPeakBytes = Debug.getNativeHeapAllocatedSize()
        writeDiagnostic(
            "=== DIAGNOSTICO KARAOKE PLEXOH ===\n" +
                "InicioEpochMs=${System.currentTimeMillis()}\n" +
                "Dispositivo=${Build.MANUFACTURER} ${Build.MODEL}\n" +
                "Android=${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n" +
                "ABI=${Build.SUPPORTED_ABIS.joinToString(",")}\n" +
                "Procesadores=${Runtime.getRuntime().availableProcessors()}\n" +
                "HeapMaxMiB=${Runtime.getRuntime().maxMemory() / MIB}\n" +
                "NativeHeapInicialMiB=${Debug.getNativeHeapAllocatedSize() / MIB}\n" +
                "NativeHeapSizeInicialMiB=${Debug.getNativeHeapSize() / MIB}\n" +
                "EntradaBytes=${inputFile.length()}\n" +
                "Salida=${outputFile.name}\n" +
                "Modelo=UVR-MDX-NET-Inst_HQ_3 (ONNX)\n" +
                diagnosticInfo +
                "Nota=El informe contiene métricas; no incluye el audio.\n"
        )
        val header = readWavHeader(inputFile)
        val channels = header.channels.coerceAtLeast(1)
        val bytesPerFrame = channels * 2
        val totalSamples = (header.dataSize / bytesPerFrame).toInt().coerceAtLeast(0)
        if (totalSamples == 0) {
            writeEmptyWav(outputFile, header.sampleRate.coerceAtLeast(44100), 2)
            writeDiagnostic("RESULTADO=entrada_sin_muestras\n")
            return
        }
        writeDiagnostic(
            "SampleRate=${header.sampleRate}\nCanalesEntrada=${channels}\n" +
                "DuracionEntradaSeg=${"%.3f".format(java.util.Locale.US, totalSamples.toDouble() / header.sampleRate.coerceAtLeast(1))}\n"
        )

        val chunkHop = chunkStepSamples
        val chunkLeft = FloatArray(chunkSamples)
        val chunkRight = FloatArray(chunkSamples)
        val prevTailL = FloatArray(overlapSamples)
        val prevTailR = FloatArray(overlapSamples)
        var hasPrevTail = false

        val readBuffer = ByteArray(chunkHop * bytesPerFrame)
        val writeBuffer = ByteArray(chunkSamples * 4)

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
                    maxSamples = overlapSamples,
                    remainingDataBytes = header.dataSize,
                    outLeft = chunkLeft,
                    outRight = chunkRight,
                    destOffset = 0
                )
                var remainingBytes = (header.dataSize - carrySamples.toLong() * bytesPerFrame).coerceAtLeast(0L)

                while (carrySamples > 0) {
                    if (shouldStop()) {
                        writeDiagnostic(
                            "RESULTADO=CANCELADO procesadas=$processedSamples/$totalSamples " +
                                "transcurridoMs=${SystemClock.elapsedRealtime() - startedAt}\n"
                        )
                        throw CancellationException("Procesamiento ONNX cancelado")
                    }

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
                    if (chunkLen < chunkSamples) {
                        chunkLeft.fill(0f, chunkLen, chunkSamples)
                        chunkRight.fill(0f, chunkLen, chunkSamples)
                    }

                    val chunkStartedAt = SystemClock.elapsedRealtime()
                    val runtime = Runtime.getRuntime()
                    Log.i(
                        TAG,
                        "Chunk inicio: procesadas=$processedSamples/$totalSamples, " +
                            "heapLibreMiB=${runtime.freeMemory() / MIB}, " +
                            "heapTotalMiB=${runtime.totalMemory() / MIB}, " +
                            "heapMaxMiB=${runtime.maxMemory() / MIB}"
                    )
                    try {
                        processChunkStereo(chunkLeft, chunkRight)
                    } catch (t: Throwable) {
                        writeDiagnostic(
                            "ERROR_CHUNK procesadas=$processedSamples/$totalSamples " +
                                "tipo=${t.javaClass.name} mensaje=${sanitizeKaraokeDiagnosticText(t.message.orEmpty())}\n"
                        )
                        throw t
                    }
                    val elapsedMs = SystemClock.elapsedRealtime() - startedAt
                    val etaMs = if (processedSamples > 0) {
                        (elapsedMs.toDouble() * (totalSamples - processedSamples).coerceAtLeast(0) / processedSamples).toLong()
                    } else {
                        -1L
                    }
                    val freeMiB = runtime.freeMemory() / MIB
                    nativeHeapPeakBytes = maxOf(nativeHeapPeakBytes, Debug.getNativeHeapAllocatedSize())
                    writeDiagnostic(
                        "CHUNK ${diagnosticChunkCount} muestras=$processedSamples/$totalSamples " +
                            "transcurridoMs=$elapsedMs etaMs=$etaMs heapLibreMiB=$freeMiB " +
                            "heapTotalMiB=${runtime.totalMemory() / MIB} heapMaxMiB=${runtime.maxMemory() / MIB} " +
                            "nativeHeapMiB=${Debug.getNativeHeapAllocatedSize() / MIB}\n"
                    )
                    Log.i(
                        TAG,
                        "Chunk terminado en ${SystemClock.elapsedRealtime() - chunkStartedAt} ms; " +
                            "heapLibreMiB=${runtime.freeMemory() / MIB}"
                    )

                    val overlapCount = if (hasPrevTail) minOf(overlapSamples, chunkLen) else 0
                    val directStart = overlapCount
                    val writeCount = if (chunkLen < chunkSamples) chunkLen else chunkHop

                    var outByteIdx = 0
                    for (i in 0 until overlapCount) {
                        val fade = (i + 1).toFloat() / (overlapSamples + 1).toFloat()
                        val lVal = (prevTailL[i] * (1f - fade) + chunkResL[i] * fade).coerceIn(-1.0f, 1.0f)
                        val rVal = (prevTailR[i] * (1f - fade) + chunkResR[i] * fade).coerceIn(-1.0f, 1.0f)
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

                    if (chunkLen < chunkSamples) {
                        break
                    }

                    // Save second half for overlap averaging with next chunk and shift input window
                    System.arraycopy(chunkResL, chunkHop, prevTailL, 0, overlapSamples)
                    System.arraycopy(chunkResR, chunkHop, prevTailR, 0, overlapSamples)
                    hasPrevTail = true

                    System.arraycopy(chunkLeft, chunkHop, chunkLeft, 0, overlapSamples)
                    System.arraycopy(chunkRight, chunkHop, chunkRight, 0, overlapSamples)
                    carrySamples = overlapSamples
                }
                output.flush()
            }
        }

        patchWavHeader(outputFile, sampleRate = 44100, channels = 2, dataSize = totalWrittenBytes.toInt())
        val elapsedMs = SystemClock.elapsedRealtime() - startedAt
        val processedDurationSec = processedSamples.toDouble() / 44100.0
        val realtimeFactor = if (elapsedMs > 0L) processedDurationSec / (elapsedMs / 1000.0) else 0.0
        writeDiagnostic(
            "RESULTADO=OK\nChunks=$diagnosticChunkCount\nTiempoTotalMs=$elapsedMs\n" +
                "STFTTotalMs=${diagnosticTotals[0]}\nONNXTotalMs=${diagnosticTotals[1]}\n" +
                "ISTFTTotalMs=${diagnosticTotals[2]}\n" +
                "NativeHeapPicoObservadoMiB=${nativeHeapPeakBytes / MIB}\n" +
                "NativeHeapFinalMiB=${Debug.getNativeHeapAllocatedSize() / MIB}\n" +
                "NativeHeapSizeFinalMiB=${Debug.getNativeHeapSize() / MIB}\n" +
                "SalidaBytes=$totalWrittenBytes\n" +
                "DuracionProcesadaSeg=${"%.3f".format(java.util.Locale.US, processedDurationSec)}\n" +
                "FactorTiempoReal=${"%.4f".format(java.util.Locale.US, realtimeFactor)}\n"
        )
        Log.i(TAG, "Informe de diagnóstico actualizado")
    }

    private fun processChunkStereo(chunkLeft: FloatArray, chunkRight: FloatArray) {
        // Separate CPU timings so device logs reveal whether the bottleneck is
        // our Kotlin STFT/ISTFT implementation or ONNX model inference.
        val stftStartedAt = SystemClock.elapsedRealtime()
        computeStft(chunkLeft, stftRealL, stftImagL)
        computeStft(chunkRight, stftRealR, stftImagR)
        val stftMs = SystemClock.elapsedRealtime() - stftStartedAt

        val planeSize = dimF * dimT
        tensorData.position(0)

        val activeFrames = minOf(stftFrames, dimT)
        for (f in 0 until dimF) {
            val stftRowOffset = f * stftFrames
            val tensorRowOffset = f * dimT
            for (t in 0 until activeFrames) {
                val srcIdx = stftRowOffset + t
                val dstIdx = tensorRowOffset + t
                tensorData.put(0 * planeSize + dstIdx, stftRealL[srcIdx])
                tensorData.put(1 * planeSize + dstIdx, stftImagL[srcIdx])
                tensorData.put(2 * planeSize + dstIdx, stftRealR[srcIdx])
                tensorData.put(3 * planeSize + dstIdx, stftImagR[srcIdx])
            }
        }

        if (shouldStop()) throw CancellationException("Procesamiento ONNX cancelado")
        val shape = longArrayOf(1, 4, dimF.toLong(), dimT.toLong())
        tensorData.position(0)

        val inferenceStartedAt = SystemClock.elapsedRealtime()
        OnnxTensor.createTensor(env, tensorData, shape).use { inputTensor ->
            val inputs = mapOf(session.inputNames.iterator().next() to inputTensor)
            session.run(inputs).use { result ->
                val outputTensor = result.get(0) as OnnxTensor
                val outputBuffer = outputTensor.floatBuffer
                outputBuffer.rewind()

                // Read ONNX output directly into the four reusable planes.
                // Avoid a second 12 MiB FloatArray copy on memory-constrained phones.
                val expectedValues = planeSize * 4
                check(outputBuffer.remaining() >= expectedValues) {
                    "ONNX output incompleto: ${outputBuffer.remaining()} valores; esperados al menos $expectedValues"
                }
                outputBuffer.get(outRealL, 0, planeSize)
                outputBuffer.get(outImagL, 0, planeSize)
                outputBuffer.get(outRealR, 0, planeSize)
                outputBuffer.get(outImagR, 0, planeSize)
            }
        }

        val inferenceMs = SystemClock.elapsedRealtime() - inferenceStartedAt
        if (shouldStop()) throw CancellationException("Procesamiento ONNX cancelado")
        val istftStartedAt = SystemClock.elapsedRealtime()
        computeIstft(outRealL, outImagL, chunkResL)
        computeIstft(outRealR, outImagR, chunkResR)
        val istftMs = SystemClock.elapsedRealtime() - istftStartedAt
        diagnosticChunkCount++
        diagnosticTotals[0] += stftMs
        diagnosticTotals[1] += inferenceMs
        diagnosticTotals[2] += istftMs
        writeDiagnostic("PERFIL chunk=$diagnosticChunkCount STFTms=$stftMs ONNXms=$inferenceMs ISTFTms=$istftMs\n")
        Log.i(TAG, "Perfil chunk: STFT=${stftMs}ms, ONNX=${inferenceMs}ms, ISTFT=${istftMs}ms")
    }

    private fun writeDiagnostic(line: String) {
        val file = activeDiagnosticFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.appendText(line, Charsets.UTF_8)
        }.onFailure { Log.w(TAG, "No se pudo escribir informe diagnóstico (${it.javaClass.simpleName})") }
    }

    private fun computeStft(samples: FloatArray, outReal: FloatArray, outImag: FloatArray) {
        // The MDX-Net input expects dimT centered STFT frames. Centering the
        // window (with zero-padding at the boundaries) yields exactly dimT
        // frames for chunkSamples = (dimT - 1) * hopLength.
        for (t in 0 until dimT) {
            val frameStart = t * hopLength - nFft / 2
            fftBuffer.fill(0f)
            for (i in 0 until nFft) {
                val sampleIndex = frameStart + i
                if (sampleIndex in samples.indices) {
                    fftBuffer[i] = samples[sampleIndex] * hannWindow[i]
                }
            }
            fftZeroImag.fill(0f)
            radix2Fft(fftBuffer, fftZeroImag, fftOutReal, fftOutImag)

            for (f in 0 until dimF) {
                val idx = f * dimT + t
                outReal[idx] = fftOutReal[f]
                outImag[idx] = fftOutImag[f]
            }
        }
    }

    private fun computeIstft(real: FloatArray, imag: FloatArray, output: FloatArray) {
        val targetSize = output.size
        output.fill(0f)
        istftWeightSum.fill(0f)

        for (t in 0 until dimT) {
            fftInReal.fill(0f)
            fftInImag.fill(0f)

            for (f in 0 until dimF) {
                val idx = f * dimT + t
                val r = real[idx]
                val im = imag[idx]
                fftInReal[f] = r
                fftInImag[f] = im
                if (f > 0 && f < fftSize / 2) {
                    fftInReal[fftSize - f] = r
                    fftInImag[fftSize - f] = -im
                }
            }

            // Inverse FFT via conjugation, preserving the model's 6144-point grid.
            for (k in 0 until fftSize) {
                fftInImag[k] = -fftInImag[k]
            }

            radix2Fft(fftInReal, fftInImag, ifftOutReal, ifftOutImag)
            val scale = 1.0f / fftSize
            val frameStart = t * hopLength - nFft / 2

            // Centered inverse STFT: discard the padded samples outside this chunk.
            for (i in 0 until nFft) {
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
        if (fftSize % 3 != 0) {
            // The FAST MDX model uses a 4096-point power-of-two FFT.
            System.arraycopy(inReal, 0, outReal, 0, fftSize)
            System.arraycopy(inImag, 0, outImag, 0, fftSize)
            fftPowerOfTwo(outReal, outImag, fftSize, inverse = false)
            return
        }

        // Mixed-radix decomposition for the 6144-point HQ model.
        for (j in 0 until fftSizeRadix2) {
            val inputIndex = j * 3
            fftPart0Real[j] = inReal[inputIndex]
            fftPart0Imag[j] = inImag[inputIndex]
            fftPart1Real[j] = inReal[inputIndex + 1]
            fftPart1Imag[j] = inImag[inputIndex + 1]
            fftPart2Real[j] = inReal[inputIndex + 2]
            fftPart2Imag[j] = inImag[inputIndex + 2]
        }

        fftPowerOfTwo(fftPart0Real, fftPart0Imag, fftSizeRadix2, inverse = false)
        fftPowerOfTwo(fftPart1Real, fftPart1Imag, fftSizeRadix2, inverse = false)
        fftPowerOfTwo(fftPart2Real, fftPart2Imag, fftSizeRadix2, inverse = false)

        for (k in 0 until fftSize) {
            val q = k % fftSizeRadix2
            val w1r = fftTwiddleReal[k]
            val w1i = fftTwiddleImag[k]
            val w2Index = (k * 2) % fftSize
            val w2r = fftTwiddleReal[w2Index]
            val w2i = fftTwiddleImag[w2Index]

            val p1r = fftPart1Real[q] * w1r - fftPart1Imag[q] * w1i
            val p1i = fftPart1Real[q] * w1i + fftPart1Imag[q] * w1r
            val p2r = fftPart2Real[q] * w2r - fftPart2Imag[q] * w2i
            val p2i = fftPart2Real[q] * w2i + fftPart2Imag[q] * w2r

            outReal[k] = fftPart0Real[q] + p1r + p2r
            outImag[k] = fftPart0Imag[q] + p1i + p2i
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
