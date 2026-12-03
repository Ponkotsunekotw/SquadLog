package com.squadlog.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.util.UUID

data class PendingImport(
    val fileName: String,
    val entries: List<LogEntry>,
    val stats: ParseStats
)

data class SquadLogUiState(
    val sourceFileName: String = "",
    val entries: List<LogEntry> = emptyList(),
    val stats: ParseStats = ParseStats(),
    val pendingImport: PendingImport? = null,
    val completedSpeakers: Set<String> = emptySet(),
    val completedRangeCutoff: LocalDate? = null,
    val completedMaxDates: Map<String, LocalDate> = emptyMap(),
    val blacklist: BlacklistConfig = BlacklistConfig(),
    val geminiApiKey: String = "",
    val selectedModel: String = "gemini-3.5-flash-lite",
    val filterMode: String = "all", // "all", "anomaly", "included"
    val anomalyOnlyIncluded: Boolean = false,
    val selectedSpeaker: String? = null,
    val calendarSpeaker: String? = null,
    val sortByReportDate: Boolean = true,
    val isBusy: Boolean = false,
    val statusMessage: String? = null
) {
    val availableSpeakers: List<String>
        get() {
            val distinct = entries.map { it.speaker }.distinct().sorted()
            val incomplete = distinct.filter { it !in completedSpeakers }
            val completed = distinct.filter { it in completedSpeakers }
            return incomplete + completed
        }

    fun exportCandidates(): List<LogEntry> {
        val base = entries.filter { e ->
            e.included && (selectedSpeaker == null || e.speaker == selectedSpeaker)
        }
        return if (sortByReportDate) {
            base.sortedWith(compareBy<LogEntry>({ it.reportDate ?: it.uploadDate }, { it.uploadDate }, { it.uploadTime }))
        } else {
            base
        }
    }
}

class SquadLogViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("squadlog_prefs", Context.MODE_PRIVATE)
    private val savedLogsFile = File(application.filesDir, "saved_logs.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val analyzer = GeminiBatchAnalyzer()

    private val _uiState = MutableStateFlow(SquadLogUiState())
    val uiState: StateFlow<SquadLogUiState> = _uiState.asStateFlow()

    init {
        val savedBl = prefs.getString("blacklist_json", null)?.let { raw ->
            runCatching { json.decodeFromString<BlacklistConfig>(raw) }.getOrNull()
        } ?: BlacklistConfig()
        val savedStore = if (savedLogsFile.exists()) {
            runCatching {
                json.decodeFromString<SavedLogStore>(savedLogsFile.readText(Charsets.UTF_8))
            }.getOrNull()
        } else null
        _uiState.update {
            it.copy(
                sourceFileName = savedStore?.sourceFileName.orEmpty(),
                entries = savedStore?.entries.orEmpty(),
                stats = savedStore?.stats ?: ParseStats(),
                completedSpeakers = savedStore?.completedSpeakers.orEmpty(),
                completedRangeCutoff = savedStore?.completedRangeCutoff,
                completedMaxDates = savedStore?.completedMaxDates.orEmpty(),
                blacklist = savedBl,
                geminiApiKey = prefs.getString("gemini_api_key", "") ?: "",
                selectedModel = prefs.getString("selected_model", "gemini-3.5-flash-lite") ?: "gemini-3.5-flash-lite"
            )
        }
    }

    private fun persistLogs() {
        val snap = _uiState.value
        val store = SavedLogStore(
            sourceFileName = snap.sourceFileName,
            entries = snap.entries,
            stats = snap.stats,
            completedSpeakers = snap.completedSpeakers,
            completedRangeCutoff = snap.completedRangeCutoff,
            completedMaxDates = snap.completedMaxDates
        )
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                savedLogsFile.writeText(json.encodeToString(store), Charsets.UTF_8)
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun setFilterMode(mode: String) {
        _uiState.update { it.copy(filterMode = mode) }
    }

    fun toggleAnomalyOnlyIncluded() {
        _uiState.update { it.copy(anomalyOnlyIncluded = !it.anomalyOnlyIncluded) }
    }

    fun setSelectedSpeaker(speaker: String?) {
        _uiState.update { it.copy(selectedSpeaker = speaker) }
        persistLogs()
    }

    fun setCalendarSpeaker(speaker: String?) {
        _uiState.update { it.copy(calendarSpeaker = speaker) }
    }

    fun toggleSpeakerCompleted(speaker: String) {
        _uiState.update { st ->
            val wasCompleted = speaker in st.completedSpeakers
            val nextCompleted = if (wasCompleted) st.completedSpeakers - speaker else st.completedSpeakers + speaker
            val nextMaxDates = st.completedMaxDates.toMutableMap()
            var nextCutoff = st.completedRangeCutoff
            if (!wasCompleted) {
                val speakerMax = st.entries
                    .filter { it.speaker == speaker }
                    .maxOfOrNull { it.reportDate ?: it.uploadDate }
                if (speakerMax != null) {
                    nextMaxDates[speaker] = speakerMax
                    if (nextCutoff == null || speakerMax.isAfter(nextCutoff)) {
                        nextCutoff = speakerMax
                    }
                }
            }
            st.copy(
                completedSpeakers = nextCompleted,
                completedMaxDates = nextMaxDates,
                completedRangeCutoff = nextCutoff,
                statusMessage = if (wasCompleted) "已取消「$speaker」完成標記" else "已標記「$speaker」編輯完成（移至選單最下方）"
            )
        }
        persistLogs()
    }

    fun toggleSortByReportDate() {
        _uiState.update { it.copy(sortByReportDate = !it.sortByReportDate) }
    }

    fun saveApiSettings(key: String, model: String) {
        val cleanKey = key.trim()
        val cleanModel = model.trim().ifBlank { "gemini-3.5-flash-lite" }
        prefs.edit()
            .putString("gemini_api_key", cleanKey)
            .putString("selected_model", cleanModel)
            .apply()
        _uiState.update {
            it.copy(
                geminiApiKey = cleanKey,
                selectedModel = cleanModel,
                statusMessage = "已儲存 AI 設定 ($cleanModel)"
            )
        }
    }

    fun updateBlacklist(next: BlacklistConfig) {
        prefs.edit().putString("blacklist_json", json.encodeToString(next)).apply()
        _uiState.update { it.copy(blacklist = next, statusMessage = "已更新黑名單設定") }
    }

    fun importBlacklistFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    }.orEmpty()
                    val speakers = mutableListOf<String>()
                    val exacts = mutableListOf<String>()
                    val prefixes = _uiState.value.blacklist.blockedPrefixes.toMutableList()
                    var mode = 0
                    for (line in raw.lines()) {
                        val clean = line.trim()
                        if (clean.isEmpty()) continue
                        when (clean) {
                            "[SPEAKER]" -> mode = 1
                            "[CONTENT]" -> mode = 2
                            "[PREFIX]" -> mode = 3
                            else -> when (mode) {
                                1 -> speakers.add(clean)
                                2 -> exacts.add(clean)
                                3 -> if (clean !in prefixes) prefixes.add(clean)
                            }
                        }
                    }
                    BlacklistConfig(
                        blockedSpeakers = speakers.distinct(),
                        blockedExactContents = exacts.distinct(),
                        blockedPrefixes = prefixes.distinct()
                    )
                }
            }.onSuccess { cfg ->
                updateBlacklist(cfg)
                _uiState.update {
                    it.copy(statusMessage = "已匯入黑名單：${cfg.blockedSpeakers.size} 人、${cfg.blockedExactContents.size} 關鍵字")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "匯入黑名單失敗：${err.message}") }
            }
        }
    }

    fun importChatLog(context: Context, uri: Uri, displayName: String = "LINE_chat.txt") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = "正在解析對話紀錄...") }
            runCatching {
                withContext(Dispatchers.Default) {
                    val raw = context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    }.orEmpty()
                    LineLogParser.parse(raw, _uiState.value.blacklist)
                }
            }.onSuccess { (entries, stats) ->
                if (_uiState.value.entries.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            pendingImport = PendingImport(displayName, entries, stats),
                            statusMessage = null
                        )
                    }
                } else {
                    val maxDate = entries.maxOfOrNull { it.uploadDate }
                    val dateHint = if (maxDate != null) "（已自動排除最新當日，記錄至 $maxDate）" else ""
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            sourceFileName = displayName,
                            entries = entries,
                            stats = stats,
                            statusMessage = "解析完成$dateHint：共 ${stats.totalRawMessages} 則原始訊息 → 過濾 ${stats.filteredCount} 則 → 產出 ${stats.outputCount} 筆（含拆日 ${stats.multiDaySplitCount} 筆，異常 ${stats.anomalyCount} 筆）"
                        )
                    }
                    persistLogs()
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "解析失敗：${err.message}") }
            }
        }
    }

    fun importRawText(rawText: String, displayName: String = "LINE_分享文字.txt") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val (entries, stats) = withContext(Dispatchers.Default) {
                LineLogParser.parse(rawText, _uiState.value.blacklist)
            }
            if (_uiState.value.entries.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingImport = PendingImport(displayName, entries, stats)
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        sourceFileName = displayName,
                        entries = entries,
                        stats = stats,
                        statusMessage = "已從分享載入：產出 ${stats.outputCount} 筆（異常 ${stats.anomalyCount} 筆）"
                    )
                }
                persistLogs()
            }
        }
    }

    fun cancelPendingImport() {
        _uiState.update { it.copy(pendingImport = null) }
    }

    fun confirmImport(merge: Boolean) {
        val pending = _uiState.value.pendingImport ?: return
        val currentState = _uiState.value
        val previousCutoff = currentState.entries
            .filter { it.speaker in currentState.completedSpeakers }
            .maxOfOrNull { it.reportDate ?: it.uploadDate }
            ?: currentState.completedRangeCutoff
        if (!merge) {
            val maxDate = pending.entries.maxOfOrNull { it.uploadDate }
            val dateHint = if (maxDate != null) "（記錄至 $maxDate）" else ""
            _uiState.update {
                it.copy(
                    pendingImport = null,
                    sourceFileName = pending.fileName,
                    entries = pending.entries,
                    stats = pending.stats,
                    completedSpeakers = emptySet(),
                    completedRangeCutoff = previousCutoff,
                    statusMessage = "已覆蓋紀錄$dateHint：共 ${pending.stats.outputCount} 筆（已統一解除完成標記）"
                )
            }
        } else {
            val existing = currentState.entries
            fun signature(e: LogEntry): String =
                "${e.uploadDate}|${e.uploadTime}|${e.speaker}|${e.content.take(30)}"
            val existingKeys = existing.map(::signature).toSet()
            val added = pending.entries.filter { signature(it) !in existingKeys }
            val combined = existing + added
            _uiState.update { st ->
                st.copy(
                    pendingImport = null,
                    sourceFileName = pending.fileName,
                    entries = combined,
                    completedSpeakers = emptySet(),
                    completedRangeCutoff = previousCutoff,
                    stats = st.stats.copy(
                        outputCount = combined.size,
                        anomalyCount = combined.count { it.anomalyReason != null && it.included }
                    ),
                    statusMessage = "已接續紀錄：新增 ${added.size} 筆（總計 ${combined.size} 筆，已統一解除完成標記）"
                )
            }
        }
        persistLogs()
    }

    fun mergeWithPrevious(prevId: String, currentId: String) {
        updateEntries { list ->
            val prev = list.find { it.id == prevId } ?: return@updateEntries list
            val curr = list.find { it.id == currentId } ?: return@updateEntries list
            val mergedContent = "${prev.content}\n${curr.content}".trim()
            val remainingDup = list.count {
                it.id != currentId && it.included && it.speaker == prev.speaker && it.reportDate == prev.reportDate
            }
            val cleanedReason = if (remainingDup <= 1 && prev.anomalyReason?.contains("重複回報") == true) {
                null
            } else {
                prev.anomalyReason
            }
            list.mapNotNull { entry ->
                when (entry.id) {
                    prevId -> entry.copy(content = mergedContent, anomalyReason = cleanedReason)
                    currentId -> null
                    else -> entry
                }
            }
        }
        _uiState.update { it.copy(statusMessage = "已將重複回報併入前一則訊息") }
    }

    fun markAsLeave(speaker: String, date: LocalDate) {
        val leaveEntry = LogEntry(
            id = UUID.randomUUID().toString().take(8),
            uploadDate = date,
            uploadTime = "18:00",
            speaker = speaker,
            reportDate = date,
            content = "請假",
            anomalyReason = "手動標註請假",
            included = true
        )
        updateEntries { list -> list + leaveEntry }
        _uiState.update { it.copy(statusMessage = "已將 $speaker $date 標註為請假") }
    }

    fun clearAllLogs() {
        _uiState.update {
            it.copy(
                sourceFileName = "",
                entries = emptyList(),
                stats = ParseStats(),
                selectedSpeaker = null,
                completedSpeakers = emptySet(),
                completedRangeCutoff = null,
                completedMaxDates = emptyMap(),
                statusMessage = "已清空所有儲存紀錄"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { if (savedLogsFile.exists()) savedLogsFile.delete() }
        }
    }

    fun clearLogsInRange(startDate: LocalDate, endDate: LocalDate) {
        val beforeCount = _uiState.value.entries.size
        updateEntries { list ->
            list.filter { e ->
                val d = e.reportDate ?: e.uploadDate
                d.isBefore(startDate) || d.isAfter(endDate)
            }
        }
        val removed = beforeCount - _uiState.value.entries.size
        _uiState.update { it.copy(statusMessage = "已清除 $startDate ~ $endDate 區間共 $removed 筆紀錄") }
    }

    fun lockAllLogs() {
        updateEntries { list -> list.map { it.copy(locked = true) } }
        _uiState.update { it.copy(statusMessage = "已鎖定全部 ${it.entries.size} 筆紀錄（僅於月曆唯讀查看）") }
    }

    fun unlockAllLogs() {
        updateEntries { list -> list.map { it.copy(locked = false) } }
        _uiState.update { it.copy(statusMessage = "已解鎖全部紀錄") }
    }

    fun setLockInRange(startDate: LocalDate, endDate: LocalDate, lock: Boolean) {
        var affected = 0
        updateEntries { list ->
            list.map { e ->
                val d = e.reportDate ?: e.uploadDate
                if (!d.isBefore(startDate) && !d.isAfter(endDate)) {
                    affected++
                    e.copy(locked = lock)
                } else {
                    e
                }
            }
        }
        val action = if (lock) "鎖定" else "解鎖"
        _uiState.update { it.copy(statusMessage = "已$action $startDate ~ $endDate 區間共 $affected 筆紀錄") }
    }

    fun toggleEntryIncluded(id: String) {
        updateEntries { list ->
            list.map { if (it.id == id) it.copy(included = !it.included) else it }
        }
    }

    fun deleteEntry(id: String) {
        updateEntries { list ->
            list.filterNot { it.id == id }
        }
        _uiState.update { it.copy(statusMessage = "已刪除該筆日誌") }
    }

    fun markRecommendedForAi(id: String, recommended: Boolean) {
        updateEntries { list ->
            list.map { if (it.id == id) it.copy(recommendedForAi = recommended) else it }
        }
        _uiState.update {
            it.copy(statusMessage = if (recommended) "已送入「推薦校正」" else "已取消推薦校正標記")
        }
    }

    fun editEntry(id: String, newReportDate: LocalDate?, newContent: String, included: Boolean) {
        updateEntries { list ->
            list.map {
                if (it.id == id) {
                    it.copy(
                        reportDate = newReportDate,
                        content = newContent.trim(),
                        anomalyReason = null,
                        included = included
                    )
                } else it
            }
        }
    }

    private fun updateEntries(transform: (List<LogEntry>) -> List<LogEntry>) {
        _uiState.update { st ->
            val next = transform(st.entries)
            st.copy(
                entries = next,
                stats = st.stats.copy(
                    outputCount = next.size,
                    anomalyCount = next.count { it.anomalyReason != null && it.included }
                )
            )
        }
        persistLogs()
    }

    fun runAiCorrectionOnAnomalies(targetIds: Set<String>? = null) {
        val st = _uiState.value
        if (st.geminiApiKey.isBlank()) {
            _uiState.update { it.copy(statusMessage = "請先至「AI 與匯出」設定頁填入 Gemini API Key") }
            return
        }
        val targets = if (targetIds != null) {
            st.entries.filter { it.id in targetIds }
        } else {
            st.entries.filter { it.recommendedForAi && !it.aiChecked }
        }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "目前沒有待 AI 校正的項目") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = "正在請 AI 判讀 ${targets.size} 筆訊息...") }
            val replacements = mutableMapOf<String, List<LogEntry>>()
            var errorMsg: String? = null
            for (chunk in targets.chunked(10)) {
                val res = analyzer.analyzeAnomalies(st.geminiApiKey, st.selectedModel, chunk)
                res.onSuccess { map -> replacements.putAll(map) }
                    .onFailure { err -> errorMsg = err.message }
                if (errorMsg != null) break
            }

            if (errorMsg != null && replacements.isEmpty()) {
                _uiState.update { it.copy(isBusy = false, statusMessage = "AI 校正失敗：$errorMsg") }
                return@launch
            }

            updateEntries { current ->
                current.flatMap { e ->
                    replacements[e.id]?.map { it.copy(recommendedForAi = false) } ?: listOf(e)
                }
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "✨ AI 已完成 ${replacements.size} 筆修正與過濾" + (errorMsg?.let { e -> "（部分失敗：$e）" } ?: "")
                )
            }
        }
    }

    fun exportXlsxToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        XlsxExporter.exportXlsx(_uiState.value.exportCandidates(), out)
                    } ?: error("無法寫入檔案")
                }
            }.onSuccess {
                _uiState.update { it.copy(isBusy = false, statusMessage = "✅ 已成功匯出 Excel (.xlsx)！") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "匯出失敗：${err.message}") }
            }
        }
    }

    fun exportTxtToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        XlsxExporter.exportTxt(_uiState.value.exportCandidates(), out)
                    } ?: error("無法寫入檔案")
                }
            }.onSuccess {
                _uiState.update { it.copy(isBusy = false, statusMessage = "✅ 已成功匯出 output.txt！") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "匯出失敗：${err.message}") }
            }
        }
    }

    fun shareXlsx(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val file = File(dir, "特攻隊日誌_${LocalDate.now()}_${System.currentTimeMillis() % 10000}.xlsx")
                    file.outputStream().use { out ->
                        XlsxExporter.exportXlsx(_uiState.value.exportCandidates(), out)
                    }
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
            }.onSuccess { shareUri ->
                _uiState.update { it.copy(isBusy = false) }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "分享日誌 Excel (.xlsx)"))
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "分享失敗：${err.message}") }
            }
        }
    }

    fun exportJsonToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val st = _uiState.value
                    val payload = SavedLogStore(
                        sourceFileName = st.sourceFileName,
                        entries = st.exportCandidates(),
                        stats = st.stats
                    )
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.encodeToString(payload).toByteArray(Charsets.UTF_8))
                    } ?: error("無法寫入檔案")
                }
            }.onSuccess {
                _uiState.update { it.copy(isBusy = false, statusMessage = "✅ 已成功匯出日誌 .json！") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "匯出 JSON 失敗：${err.message}") }
            }
        }
    }

    fun shareJson(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val st = _uiState.value
                    val payload = SavedLogStore(
                        sourceFileName = st.sourceFileName,
                        entries = st.exportCandidates(),
                        stats = st.stats
                    )
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val file = File(dir, "特攻隊日誌_${LocalDate.now()}_${System.currentTimeMillis() % 10000}.json")
                    file.writeText(json.encodeToString(payload), Charsets.UTF_8)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
            }.onSuccess { shareUri ->
                _uiState.update { it.copy(isBusy = false) }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "分享日誌 JSON (.json)"))
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "分享 JSON 失敗：${err.message}") }
            }
        }
    }
}
