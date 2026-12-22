package com.example.domain.engine

import android.content.Context
import android.os.StatFs
import com.example.core.NetworkSecurityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class HfModelCandidate(
    val repoId: String,
    val downloads: Long,
    val likes: Int,
    val ggufFiles: List<HfGgufFile> = emptyList(),
)

data class HfGgufFile(
    val fileName: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val sha256: String = "",
)

data class DownloadProgress(
    val isActive: Boolean = false,
    val fileName: String = "",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val statusText: String = "",
    val error: String = "",
) {
    val fraction: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

enum class ModelPresetCategory(val label: String) {
    ALL("Все"),
    COMPACT("Быстрые"),
    BALANCED("3B–4B"),
    REASONING("Рассуждения"),
    CODE("Код"),
    LARGE("7B–8B"),
}

data class RecommendedModelPreset(
    val id: String,
    val title: String,
    val category: ModelPresetCategory,
    val paramsLabel: String,
    val sizeLabel: String,
    val approxSizeBytes: Long,
    val description: String,
    val repoId: String,
    val defaultFileName: String,
) {
    val repoUrl: String get() = "https://huggingface.co/$repoId"
    val directDownloadUrl: String get() = "https://huggingface.co/$repoId/resolve/main/$defaultFileName"
}

val RECOMMENDED_MODELS: List<RecommendedModelPreset> = listOf(
    // Быстрые / компактные (1B–1.7B)
    RecommendedModelPreset(
        id = "gemma3_1b",
        title = "Gemma 3 1B Instruct",
        category = ModelPresetCategory.COMPACT,
        paramsLabel = "1B • Q4_K_M",
        sizeLabel = "~0.81 ГБ",
        approxSizeBytes = 810_000_000L,
        description = "Очень лёгкая и быстрая модель Google для коротких ответов и экономии батареи.",
        repoId = "unsloth/gemma-3-1b-it-GGUF",
        defaultFileName = "gemma-3-1b-it-Q4_K_M.gguf",
    ),
    RecommendedModelPreset(
        id = "smollm2_1_7b",
        title = "SmolLM2 1.7B Instruct",
        category = ModelPresetCategory.COMPACT,
        paramsLabel = "1.7B • Q4_K_M",
        sizeLabel = "~1.06 ГБ",
        approxSizeBytes = 1_060_000_000L,
        description = "Компактная модель HuggingFaceTB с высокой скоростью (лучше для английского; для русского лучше Qwen2.5 3B).",
        repoId = "bartowski/SmolLM2-1.7B-Instruct-GGUF",
        defaultFileName = "SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
    ),
    // Сбалансированные (3B–4B)
    RecommendedModelPreset(
        id = "qwen25_3b",
        title = "Qwen2.5 3B Instruct",
        category = ModelPresetCategory.BALANCED,
        paramsLabel = "3B • Q4_K_M",
        sizeLabel = "~1.93 ГБ",
        approxSizeBytes = 2_070_000_000L,
        description = "Отлично работает с русским языком, логикой и повседневными задачами.",
        repoId = "Qwen/Qwen2.5-3B-Instruct-GGUF",
        defaultFileName = "qwen2.5-3b-instruct-q4_k_m.gguf",
    ),
    RecommendedModelPreset(
        id = "llama32_3b",
        title = "Llama 3.2 3B Instruct",
        category = ModelPresetCategory.BALANCED,
        paramsLabel = "3B • Q4_K_M",
        sizeLabel = "~2.02 ГБ",
        approxSizeBytes = 2_170_000_000L,
        description = "Быстрая универсальная модель Meta (imatrix-квантизация bartowski).",
        repoId = "bartowski/Llama-3.2-3B-Instruct-GGUF",
        defaultFileName = "Llama-3.2-3B-Instruct-Q4_K_M.gguf",
    ),
    RecommendedModelPreset(
        id = "gemma3_4b",
        title = "Gemma 3 4B Instruct",
        category = ModelPresetCategory.BALANCED,
        paramsLabel = "4B • Q4_K_M",
        sizeLabel = "~2.32 ГБ",
        approxSizeBytes = 2_490_000_000L,
        description = "Сильное мультиязычное качество Google Gemma 3 при умеренном размере.",
        repoId = "bartowski/google_gemma-3-4b-it-GGUF",
        defaultFileName = "google_gemma-3-4b-it-Q4_K_M.gguf",
    ),
    RecommendedModelPreset(
        id = "phi35_mini",
        title = "Phi-3.5 mini Instruct",
        category = ModelPresetCategory.BALANCED,
        paramsLabel = "3.8B • Q4_K_M",
        sizeLabel = "~2.39 ГБ",
        approxSizeBytes = 2_570_000_000L,
        description = "Компактная модель Microsoft с акцентом на логику и анализ текста.",
        repoId = "bartowski/Phi-3.5-mini-instruct-GGUF",
        defaultFileName = "Phi-3.5-mini-instruct-Q4_K_M.gguf",
    ),
    // Рассуждения (Thinking / Reasoning)
    RecommendedModelPreset(
        id = "deepseek_r1_1_5b",
        title = "DeepSeek-R1 Distill 1.5B",
        category = ModelPresetCategory.REASONING,
        paramsLabel = "1.5B • Q4_K_M",
        sizeLabel = "~1.12 ГБ",
        approxSizeBytes = 1_120_000_000L,
        description = "Лёгкая модель пошаговых рассуждений (DeepSeek-R1 на базе Qwen).",
        repoId = "bartowski/DeepSeek-R1-Distill-Qwen-1.5B-GGUF",
        defaultFileName = "DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
    ),
    RecommendedModelPreset(
        id = "qwen3_4b",
        title = "Qwen3 4B (Thinking)",
        category = ModelPresetCategory.REASONING,
        paramsLabel = "4B • Q4_K_M",
        sizeLabel = "~2.50 ГБ",
        approxSizeBytes = 2_500_000_000L,
        description = "Новое поколение Qwen3 с режимом рассуждений и отличным русским языком.",
        repoId = "Qwen/Qwen3-4B-GGUF",
        defaultFileName = "Qwen3-4B-Q4_K_M.gguf",
    ),
    RecommendedModelPreset(
        id = "deepseek_r1_7b",
        title = "DeepSeek-R1 Distill 7B",
        category = ModelPresetCategory.REASONING,
        paramsLabel = "7B • Q4_K_M",
        sizeLabel = "~4.68 ГБ",
        approxSizeBytes = 4_680_000_000L,
        description = "Глубокие пошаговые рассуждения для сложных задач, логики и математики.",
        repoId = "bartowski/DeepSeek-R1-Distill-Qwen-7B-GGUF",
        defaultFileName = "DeepSeek-R1-Distill-Qwen-7B-Q4_K_M.gguf",
    ),
    // Код
    RecommendedModelPreset(
        id = "qwen25_coder_3b",
        title = "Qwen2.5 Coder 3B Instruct",
        category = ModelPresetCategory.CODE,
        paramsLabel = "3B • Q4_K_M",
        sizeLabel = "~1.93 ГБ",
        approxSizeBytes = 2_070_000_000L,
        description = "Специализирована на коде (Kotlin, C++, Python, скрипты и отладка).",
        repoId = "Qwen/Qwen2.5-Coder-3B-Instruct-GGUF",
        defaultFileName = "qwen2.5-coder-3b-instruct-q4_k_m.gguf",
    ),
    RecommendedModelPreset(
        id = "qwen25_coder_7b",
        title = "Qwen2.5 Coder 7B Instruct",
        category = ModelPresetCategory.CODE,
        paramsLabel = "7B • Q4_K_M",
        sizeLabel = "~4.68 ГБ",
        approxSizeBytes = 4_680_000_000L,
        description = "Старшая модель для генерации, рефакторинга и разбора сложного кода.",
        repoId = "bartowski/Qwen2.5-Coder-7B-Instruct-GGUF",
        defaultFileName = "Qwen2.5-Coder-7B-Instruct-Q4_K_M.gguf",
    ),
    // Крупные универсальные (7B–8B)
    RecommendedModelPreset(
        id = "mistral_7b_v03",
        title = "Mistral 7B Instruct v0.3",
        category = ModelPresetCategory.LARGE,
        paramsLabel = "7B • Q4_K_M",
        sizeLabel = "~4.37 ГБ",
        approxSizeBytes = 4_370_000_000L,
        description = "Классическая универсальная модель Mistral AI для текстов, анализа и диалога.",
        repoId = "bartowski/Mistral-7B-Instruct-v0.3-GGUF",
        defaultFileName = "Mistral-7B-Instruct-v0.3-Q4_K_M.gguf",
    ),
    RecommendedModelPreset(
        id = "llama31_8b",
        title = "Llama 3.1 8B Instruct",
        category = ModelPresetCategory.LARGE,
        paramsLabel = "8B • Q4_K_M",
        sizeLabel = "~4.92 ГБ",
        approxSizeBytes = 4_920_000_000L,
        description = "Полноценная 8B-модель Meta с высоким качеством следования инструкциям.",
        repoId = "bartowski/Meta-Llama-3.1-8B-Instruct-GGUF",
        defaultFileName = "Meta-Llama-3.1-8B-Instruct-Q4_K_M.gguf",
    ),
    RecommendedModelPreset(
        id = "qwen3_8b",
        title = "Qwen3 8B (Thinking)",
        category = ModelPresetCategory.LARGE,
        paramsLabel = "8B • Q4_K_M",
        sizeLabel = "~5.03 ГБ",
        approxSizeBytes = 5_030_000_000L,
        description = "Флагманская локальная модель Qwen3 8B: русский, код и рассуждения.",
        repoId = "Qwen/Qwen3-8B-GGUF",
        defaultFileName = "Qwen3-8B-Q4_K_M.gguf",
    ),
)

/**
 * Real Hugging Face Hub API search and resumable HTTP Range downloader
 * with free-space check and SHA-256 verification.
 */
class ModelDownloadManager(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            var request = chain.request()
            var response = chain.proceed(request)
            var hops = 0
            while (response.isRedirect && hops < NetworkSecurityHelper.MAX_REDIRECTS) {
                val location = response.header("Location") ?: break
                val nextUrl = request.url.resolve(location) ?: break
                if (nextUrl.scheme != "https") {
                    response.close()
                    throw java.io.IOException("Редирект загрузки отклонён: требуется HTTPS.")
                }
                response.close()
                hops++
                request = request.newBuilder().url(nextUrl).build()
                response = chain.proceed(request)
            }
            if (response.isRedirect && hops >= NetworkSecurityHelper.MAX_REDIRECTS) {
                response.close()
                throw java.io.IOException("Превышен лимит перенаправлений при загрузке модели.")
            }
            response
        }
        .build()
) {
    private val _progress = MutableStateFlow(DownloadProgress())
    val progress: StateFlow<DownloadProgress> = _progress.asStateFlow()

    @Volatile
    private var cancelled = false

    val modelsDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    fun cancelCurrent() {
        cancelled = true
    }

    suspend fun searchHuggingFace(query: String): Result<List<HfModelCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(query.ifBlank { "gguf" }, "UTF-8")
            val url = "https://huggingface.co/api/models?search=$encoded&filter=gguf&sort=downloads&direction=-1&limit=15"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Hugging Face API HTTP ${resp.code}")
                val arr = JSONArray(resp.body?.string().orEmpty())
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.optString("id")
                        if (id.isNotBlank()) {
                            add(
                                HfModelCandidate(
                                    repoId = id,
                                    downloads = o.optLong("downloads", 0L),
                                    likes = o.optInt("likes", 0),
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun listRepoGgufFiles(repoId: String): Result<List<HfGgufFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://huggingface.co/api/models/$repoId/tree/main"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} при чтении файлов $repoId")
                val arr = JSONArray(resp.body?.string().orEmpty())
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val path = o.optString("path")
                        if (path.endsWith(".gguf", ignoreCase = true)) {
                            val lfs = o.optJSONObject("lfs")
                            val size = lfs?.optLong("size") ?: o.optLong("size", 0L)
                            val oid = lfs?.optString("oid", "") ?: ""
                            add(
                                HfGgufFile(
                                    fileName = path,
                                    sizeBytes = size,
                                    downloadUrl = "https://huggingface.co/$repoId/resolve/main/$path",
                                    sha256 = oid,
                                )
                            )
                        }
                    }
                }.sortedBy { it.sizeBytes }
            }
        }
    }

    /**
     * Downloads a GGUF file with HTTP Range resume support and disk-space verification.
     */
    suspend fun downloadResumable(
        url: String,
        fileName: String,
        expectedSize: Long,
        expectedSha256: String = "",
    ): Result<File> = withContext(Dispatchers.IO) {
        cancelled = false
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val target = File(modelsDir, safeName)
        val partFile = File(modelsDir, "$safeName.part")

        val availSpace = runCatching { StatFs(modelsDir.absolutePath).availableBytes }.getOrDefault(0L)
        if (expectedSize > 0 && availSpace > 0 && expectedSize + (128L * 1024 * 1024) > availSpace) {
            val msg = "Недостаточно места: нужно ~${expectedSize / (1024 * 1024)} МБ + запас."
            _progress.value = DownloadProgress(error = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        _progress.value = DownloadProgress(
            isActive = true,
            fileName = safeName,
            downloadedBytes = existingBytes,
            totalBytes = expectedSize,
            statusText = if (existingBytes > 0) "Продолжение загрузки…" else "Подключение…",
        )

        return@withContext runCatching {
            require(url.trim().startsWith("https://", ignoreCase = true)) {
                "Загрузка моделей разрешена только по защищённому протоколу HTTPS."
            }
            val reqBuilder = Request.Builder().url(url).get()
            if (existingBytes > 0) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    error("Ошибка загрузки HTTP ${resp.code}: ${resp.message}")
                }
                val isResume = resp.code == 206
                val startOffset = if (isResume) existingBytes else 0L
                val body = resp.body ?: error("Пустое тело ответа")
                val total = if (isResume) {
                    startOffset + body.contentLength().coerceAtLeast(0L)
                } else {
                    body.contentLength().takeIf { it > 0 } ?: expectedSize
                }

                RandomAccessFile(partFile, "rw").use { raf ->
                    if (isResume) raf.seek(startOffset) else raf.setLength(0L)
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = startOffset
                    var windowBytes = 0L
                    var windowStart = System.currentTimeMillis()
                    var currentSpeed = 0L

                    body.byteStream().use { input ->
                        while (true) {
                            if (cancelled) {
                                _progress.value = _progress.value.copy(
                                    isActive = false,
                                    statusText = "Загрузка приостановлена (можно продолжить)"
                                )
                                error("Загрузка приостановлена")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            downloaded += read
                            windowBytes += read
                            val now = System.currentTimeMillis()
                            if (now - windowStart >= 400) {
                                currentSpeed = (windowBytes * 1000L) / (now - windowStart).coerceAtLeast(1L)
                                windowBytes = 0L
                                windowStart = now
                                _progress.value = DownloadProgress(
                                    isActive = true,
                                    fileName = safeName,
                                    downloadedBytes = downloaded,
                                    totalBytes = total,
                                    speedBytesPerSec = currentSpeed,
                                    statusText = "Загрузка…",
                                )
                            }
                        }
                    }
                }
            }

            if (target.exists()) target.delete()
            if (!partFile.renameTo(target)) {
                partFile.copyTo(target, overwrite = true)
                partFile.delete()
            }

            if (expectedSha256.isNotBlank()) {
                _progress.value = _progress.value.copy(statusText = "Проверка SHA-256…")
                val actual = computeFileSha256(target)
                if (!actual.equals(expectedSha256, ignoreCase = true)) {
                    error("SHA-256 не совпал! Ожидался ${expectedSha256.take(12)}…, получен ${actual.take(12)}…")
                }
            }

            _progress.value = DownloadProgress(
                isActive = false,
                fileName = safeName,
                downloadedBytes = target.length(),
                totalBytes = target.length(),
                statusText = "Готово",
            )
            target
        }.onFailure { e ->
            if (!cancelled) {
                _progress.value = _progress.value.copy(
                    isActive = false,
                    error = NetworkSecurityHelper.redactSecrets(e.message ?: "Ошибка загрузки"),
                )
            }
        }
    }

    suspend fun computeFileSha256(file: File): String = withContext(Dispatchers.IO) {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            var n: Int
            while (input.read(buf).also { n = it } != -1) {
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }
}
