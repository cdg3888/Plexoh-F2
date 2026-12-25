package com.cdgapp.plexoh.karaoke.data.ai

import android.app.ActivityManager
import android.content.Context

/**
 * Model-specific geometry is verified against the ONNX graph before inference starts.
 * FAST uses the 4096-point / 2048-bin MDX model; HIGH_QUALITY preserves the existing HQ model.
 */
enum class KaraokeQualityProfile(
    val modelFileName: String,
    val modelUrls: List<String>,
    val expectedSha256: String,
    val nFft: Int,
    val dimF: Int,
    val dimT: Int,
    val hopLength: Int,
    val overlapRatio: Float
) {
    FAST(
        modelFileName = "UVR_MDXNET_9482.onnx",
        modelUrls = listOf(
            "https://huggingface.co/Politrees/UVR_resources/resolve/main/models/MDXNet/UVR_MDXNET_9482.onnx",
            "https://huggingface.co/seanghay/uvr_models/resolve/main/UVR_MDXNET_9482.onnx?download=true",
            "https://huggingface.co/k2-fsa/sherpa-onnx-models/resolve/main/source-separation-models/UVR_MDXNET_9482.onnx?download=true"
        ),
        expectedSha256 = "f4f365207c56deb115bceedff3ad8fe98a751c745f9e370cecec6226b8b47184",
        nFft = 4096,
        dimF = 2048,
        dimT = 256,
        hopLength = 1024,
        overlapRatio = 0.25f
    ),
    HIGH_QUALITY(
        modelFileName = "UVR-MDX-NET-Inst_HQ_3.onnx",
        modelUrls = listOf(
            "https://huggingface.co/seanghay/uvr_models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx?download=true",
            "https://huggingface.co/Blane187/all_public_uvr_models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx?download=true",
            "https://huggingface.co/k2-fsa/sherpa-onnx-models/resolve/main/source-separation-models/UVR-MDX-NET-Inst_HQ_3.onnx?download=true"
        ),
        expectedSha256 = "317554b07fe1ea5279a77f2b1520a41ea4b93432560c4ffd08792c30fddf9adc",
        nFft = 6144,
        dimF = 3072,
        dimT = 256,
        hopLength = 1024,
        overlapRatio = 0.5f
    );

    companion object {
        const val PREFERENCES_NAME = "karaoke_studio_preferences"
        const val PREFERENCE_KEY = "karaoke_quality_profile"
        private const val FOUR_GIB_BYTES = 4L * 1024L * 1024L * 1024L
        private const val EIGHT_HUNDRED_MIB_BYTES = 800L * 1024L * 1024L

        fun recommended(context: Context): KaraokeQualityProfile {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memoryInfo = ActivityManager.MemoryInfo()
            manager?.getMemoryInfo(memoryInfo)
            val totalMemory = memoryInfo.totalMem
            val availableMemory = memoryInfo.availMem
            val isLowEnd = manager?.isLowRamDevice == true ||
                (totalMemory > 0L && totalMemory <= FOUR_GIB_BYTES) ||
                (availableMemory > 0L && availableMemory < EIGHT_HUNDRED_MIB_BYTES)
            // If memory information is unavailable (e.g. a test environment), preserve HQ behavior.
            return if (isLowEnd) FAST else HIGH_QUALITY
        }

        fun selectedOrRecommended(context: Context): KaraokeQualityProfile {
            val stored = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getString(PREFERENCE_KEY, null)
            return entries.firstOrNull { it.name == stored } ?: recommended(context)
        }

        fun saveSelection(context: Context, profile: KaraokeQualityProfile) {
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREFERENCE_KEY, profile.name)
                .apply()
        }
    }
}
