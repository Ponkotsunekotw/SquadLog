package com.squadlog.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit

class GeminiBatchAnalyzer {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun analyzeAnomalies(
        apiKey: String,
        model: String,
        batch: List<LogEntry>
    ): Result<Map<String, List<LogEntry>>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) error("請先設定 Gemini API Key")
            if (batch.isEmpty()) return@runCatching emptyMap()

            val sys = """
                你是醫療業務團隊的工作日誌整理專家。你會收到幾筆被規則引擎標記為「異常或疑似閒聊」的 LINE 訊息。
                請逐筆判斷：
                1. 如果是純閒聊、通知上課時間、詢問小事、與每日工作回報無關 → 標記 KEEP=false。
                2. 如果是工作日誌（包含補報多天、打錯日期、忘記寫日期、請假或支援）→ 標記 KEEP=true，並拆出每一天對應的正確回報日期（YYYY-MM-DD，參考上傳日期與內容語意修正錯字日期）。
                請嚴格用以下純文字區塊格式回覆每一筆（不要使用 JSON 或 Markdown）：
                ===ITEM===
                ID: 原始ID
                KEEP: true 或 false
                ROW: YYYY-MM-DD | 整理後的工作內容（若有多天就寫多行 ROW:）
                ===END===
            """.trimIndent()

            val userPrompt = buildString {
                batch.forEach { e ->
                    appendLine("ID=${e.id} | 上傳=${e.uploadDate} ${e.uploadTime} | 業務=${e.speaker} | 目前推算日期=${e.reportDate ?: "無"} | 異常=${e.anomalyReason ?: "無"}")
                    appendLine("內容：${e.content}")
                    appendLine("---")
                }
            }

            val payload = buildJsonObject {
                putJsonObject("systemInstruction") {
                    put("parts", buildJsonArray { addJsonObject { put("text", sys) } })
                }
                put("contents", buildJsonArray {
                    addJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray { addJsonObject { put("text", userPrompt) } })
                    }
                })
                putJsonObject("generationConfig") {
                    put("temperature", 0.2)
                }
            }

            val cleanModel = model.trim().ifBlank { "gemini-3.5-flash-lite" }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/${
                URLEncoder.encode(cleanModel, "UTF-8")
            }:generateContent?key=${URLEncoder.encode(cleanKey, "UTF-8")}"
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val raw = httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Gemini API 錯誤 (${resp.code})：${text.take(200)}")
                text
            }

            val root = json.decodeFromString<JsonObject>(raw)
            val replyText = (root["candidates"] as? JsonArray)
                ?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
                ?.joinToString("\n").orEmpty()

            parseAiResponse(batch, replyText)
        }
    }

    private fun parseAiResponse(batch: List<LogEntry>, text: String): Map<String, List<LogEntry>> {
        val byId = batch.associateBy { it.id }
        val result = mutableMapOf<String, List<LogEntry>>()
        val blocks = text.split("===ITEM===").drop(1)
        for (block in blocks) {
            val body = block.substringBefore("===END===").trim()
            var id = ""
            var keep = true
            val rows = mutableListOf<Pair<LocalDate?, String>>()
            for (line in body.lines()) {
                val l = line.trim()
                when {
                    l.startsWith("ID:") -> id = l.removePrefix("ID:").trim()
                    l.startsWith("KEEP:") -> keep = l.removePrefix("KEEP:").trim().equals("true", ignoreCase = true)
                    l.startsWith("ROW:") -> {
                        val rest = l.removePrefix("ROW:").trim()
                        val parts = rest.split("|", limit = 2)
                        if (parts.size == 2) {
                            val dt = runCatching { LocalDate.parse(parts[0].trim()) }.getOrNull()
                            rows.add(dt to parts[1].trim())
                        }
                    }
                }
            }
            val orig = byId[id] ?: continue
            if (!keep) {
                result[id] = listOf(orig.copy(included = false, anomalyReason = null, aiChecked = true))
            } else if (rows.isNotEmpty()) {
                result[id] = rows.mapIndexed { idx, (dt, content) ->
                    orig.copy(
                        id = if (idx == 0) orig.id else UUID.randomUUID().toString().take(8),
                        reportDate = dt ?: orig.reportDate,
                        content = content.ifBlank { orig.content },
                        anomalyReason = null,
                        aiChecked = true,
                        included = true
                    )
                }
            }
        }
        return result
    }
}
