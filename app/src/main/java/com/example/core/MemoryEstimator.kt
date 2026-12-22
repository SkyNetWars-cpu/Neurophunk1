package com.example.core

import com.example.data.db.ModelEntity
import kotlin.math.max

/**
 * Hardware performance profiles tuned for Snapdragon 865 (1 Prime + 3 Perf + 4 Efficiency cores)
 * and scalable to higher-RAM devices. Note: thread scaling on mobile CPUs is non-linear.
 */
enum class PerformanceProfile(
    val label: String,
    val recommendedThreads: Int,
    val recommendedContext: Int,
    val recommendedBatchSize: Int,
    val description: String,
) {
    ECO("Экономный", 2, 1024, 128, "Меньше нагрева и расхода батареи (2 потока)"),
    BALANCED("Сбалансированный (S865)", 4, 2048, 512, "Оптимум для Snapdragon 865: 4 perf/prime потока"),
    PERFORMANCE("Максимум", 6, 4096, 512, "Выше пиковое потребление RAM и возможен троттлинг (6–8 потоков)"),
}

data class RamRequirementEstimate(
    val weightsMb: Long,
    val kvCacheMb: Long,
    val computeBuffersMb: Long,
    val nativeOverheadMb: Long,
    val androidReserveMb: Long,
    val totalRequiredMb: Long,
    val availableRamMb: Long,
    val totalRamMb: Long,
    val isSafeToLoad: Boolean,
    val riskLevel: String, // SAFE | WARN | BLOCK
    val explanation: String,
)

/**
 * Realistic RAM estimator for GGUF inference on Android.
 * Never relies on file size alone — accounts for KV-cache, compute scratch buffers,
 * native runtime overhead, and mandatory Android OS headroom.
 */
object MemoryEstimator {

    fun estimate(
        fileSizeBytes: Long,
        contextLength: Int,
        batchSize: Int,
        architecture: String,
        availableRamBytes: Long,
        totalRamBytes: Long,
    ): RamRequirementEstimate {
        val weightsMb = max(1L, fileSizeBytes / (1024L * 1024L))
        val ctx = contextLength.coerceIn(256, 32768)
        val batch = batchSize.coerceIn(32, 2048)

        // Architecture-aware KV cache estimation per 1024 tokens (FP16 K+V approx)
        val kvMbPer1k = when {
            architecture.contains("qwen", true) && weightsMb < 1400 -> 48L
            architecture.contains("llama", true) && weightsMb < 2600 -> 112L
            architecture.contains("gemma", true) -> 96L
            architecture.contains("phi", true) -> 128L
            weightsMb >= 3800 -> 256L
            weightsMb >= 1900 -> 128L
            else -> 64L
        }
        val kvCacheMb = max(32L, (kvMbPer1k * ctx) / 1024L)

        // GGML compute scratch buffers grow with batch size & model width
        val computeBuffersMb = (96L + (batch / 128L) * 48L + (weightsMb / 10L).coerceAtMost(220L))

        // Native llama.cpp runtime, mmap paging overhead, tokenizer tables
        val nativeOverheadMb = 180L

        // Reserve hint for Android OS & Compose UI (informational only — never hard-blocks mmap loading)
        val totalRamMb = (totalRamBytes / (1024L * 1024L)).coerceAtLeast(1024L)
        val availableRamMb = (availableRamBytes / (1024L * 1024L)).coerceAtLeast(0L)
        val androidReserveMb = (totalRamMb / 8L).coerceIn(512L, 1600L)

        // With use_mmap = true, model weights live in evictable file-backed page cache;
        // dirty anonymous memory is primarily KV-cache + compute scratch + native runtime.
        val totalRequiredMb = weightsMb + kvCacheMb + computeBuffersMb + nativeOverheadMb
        val workingSetMb = kvCacheMb + computeBuffersMb + nativeOverheadMb
        val totalSafeCapMb = (totalRamMb - androidReserveMb).coerceAtLeast(512L)

        val (risk, safe, note) = when {
            totalRequiredMb > totalRamMb -> Triple(
                "HIGH",
                false,
                "Модель (~${totalRequiredMb} МБ с весами) больше всей RAM (${totalRamMb} МБ). Загрузка через mmap всё равно возможна, но вероятны подкачка или OOM."
            )
            totalRequiredMb > totalSafeCapMb -> Triple(
                "WARN",
                false,
                "Крупная модель (~${totalRequiredMb} МБ из ${totalRamMb} МБ RAM, рабочий буфер ~${workingSetMb} МБ). Через mmap может работать нормально — при вылете уменьшите context length."
            )
            availableRamMb > 0 && workingSetMb > availableRamMb -> Triple(
                "WARN",
                false,
                "Мало свободной RAM для KV/буферов (~${workingSetMb} МБ нужно, свободно ${availableRamMb} МБ). Закройте фоновые приложения или снизьте context length."
            )
            else -> Triple(
                "SAFE",
                true,
                "Оценка: ~${totalRequiredMb} МБ (веса ${weightsMb} mmap + KV ${kvCacheMb} + буферы ${computeBuffersMb} + runtime ${nativeOverheadMb})."
            )
        }

        return RamRequirementEstimate(
            weightsMb = weightsMb,
            kvCacheMb = kvCacheMb,
            computeBuffersMb = computeBuffersMb,
            nativeOverheadMb = nativeOverheadMb,
            androidReserveMb = androidReserveMb,
            totalRequiredMb = totalRequiredMb,
            availableRamMb = availableRamMb,
            totalRamMb = totalRamMb,
            isSafeToLoad = safe,
            riskLevel = risk,
            explanation = note,
        )
    }

    fun estimateForModel(model: ModelEntity, availableRamBytes: Long, totalRamBytes: Long): RamRequirementEstimate =
        estimate(
            fileSizeBytes = model.fileSizeBytes,
            contextLength = model.contextLength,
            batchSize = model.batchSize,
            architecture = model.architecture,
            availableRamBytes = availableRamBytes,
            totalRamBytes = totalRamBytes,
        )
}
