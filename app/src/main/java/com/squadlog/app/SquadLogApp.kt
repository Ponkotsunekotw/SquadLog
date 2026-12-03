package com.squadlog.app

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SquadLogApp(vm: SquadLogViewModel) {
    val state by vm.uiState.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current

    val pickLogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importChatLog(context, uri, queryFileName(context, uri))
        }
    }
    val saveXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) vm.exportXlsxToUri(context, uri)
    }
    val saveTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) vm.exportTxtToUri(context, uri)
    }
    val saveJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportJsonToUri(context, uri)
    }
    val pickBlacklistLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importBlacklistFile(context, uri)
    }

    val darkTheme = isSystemInDarkTheme()
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (darkTheme) darkColorScheme() else lightColorScheme()
    }

    MaterialTheme(colorScheme = colorScheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("特攻隊日誌整理 v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (state.sourceFileName.isNotBlank()) state.sourceFileName else "尚未匯入 LINE 對話檔",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        if (selectedTab == 1) {
                            val activeSp = state.calendarSpeaker?.takeIf { it in state.availableSpeakers }
                                ?: state.availableSpeakers.firstOrNull()
                            if (activeSp != null) {
                                val isDone = activeSp in state.completedSpeakers
                                val doneColor = if (darkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
                                TextButton(onClick = { vm.toggleSpeakerCompleted(activeSp) }) {
                                    Icon(
                                        imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Outlined.CheckCircle,
                                        contentDescription = "完成標記",
                                        tint = if (isDone) doneColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isDone) "已完成" else "標記完成",
                                        color = if (isDone) doneColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.ListAlt, contentDescription = "匯入與預覽") },
                        label = { Text("日誌整理") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.CalendarMonth, contentDescription = "月曆預覽") },
                        label = { Text("月曆預覽") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Block, contentDescription = "黑名單") },
                        label = { Text("黑名單") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "AI 與匯出") },
                        label = { Text("AI 與設定") }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (state.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                state.statusMessage?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = vm::clearStatus) { Text("關閉") }
                        }
                    }
                }

                when (selectedTab) {
                    0 -> LogPreviewTab(
                        state = state,
                        onImportTxt = { pickLogLauncher.launch(arrayOf("text/*", "*/*")) },
                        onRunAi = vm::runAiCorrectionOnAnomalies,
                        onShareXlsx = { vm.shareXlsx(context) },
                        onShareJson = { vm.shareJson(context) },
                        onFilterChange = vm::setFilterMode,
                        onToggleAnomalyOnlyIncluded = vm::toggleAnomalyOnlyIncluded,
                        onSelectSpeaker = vm::setSelectedSpeaker,
                        onToggleSortByReportDate = vm::toggleSortByReportDate,
                        onToggleInclude = vm::toggleEntryIncluded,
                        onDeleteEntry = vm::deleteEntry,
                        onMarkRecommendedForAi = vm::markRecommendedForAi,
                        onEditEntry = vm::editEntry
                    )
                    1 -> CalendarPreviewTab(
                        state = state,
                        darkTheme = darkTheme,
                        onSelectSpeaker = vm::setCalendarSpeaker,
                        onToggleInclude = vm::toggleEntryIncluded,
                        onEditEntry = vm::editEntry,
                        onMergeWithPrevious = vm::mergeWithPrevious,
                        onMarkAsLeave = vm::markAsLeave
                    )
                    2 -> BlacklistTab(
                        blacklist = state.blacklist,
                        onImportBlacklist = { pickBlacklistLauncher.launch(arrayOf("text/*", "*/*")) },
                        onSaveBlacklist = vm::updateBlacklist
                    )
                    else -> SettingsTab(
                        state = state,
                        onSaveApi = vm::saveApiSettings,
                        onExportTxt = { saveTxtLauncher.launch("output.txt") },
                        onExportJson = { saveJsonLauncher.launch("特攻隊日誌_${LocalDate.now()}.json") },
                        onLockAllLogs = vm::lockAllLogs,
                        onUnlockAllLogs = vm::unlockAllLogs,
                        onSetLockInRange = vm::setLockInRange,
                        onClearAllLogs = vm::clearAllLogs,
                        onClearLogsInRange = vm::clearLogsInRange
                    )
                }
            }
        }

        state.pendingImport?.let { pending ->
            AlertDialog(
                onDismissRequest = vm::cancelPendingImport,
                title = { Text("偵測到已有儲存紀錄") },
                text = {
                    Text(
                        "目前已有 ${state.entries.size} 筆儲存紀錄。\n" +
                            "新匯入「${pending.fileName}」共 ${pending.entries.size} 筆。\n" +
                            "請選擇要「覆蓋舊紀錄」或「接續紀錄」："
                    )
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.confirmImport(merge = false) }) {
                            Text("覆蓋舊紀錄")
                        }
                        Button(onClick = { vm.confirmImport(merge = true) }) {
                            Text("接續紀錄")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = vm::cancelPendingImport) {
                        Text("取消")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogPreviewTab(
    state: SquadLogUiState,
    onImportTxt: () -> Unit,
    onRunAi: (Set<String>) -> Unit,
    onShareXlsx: () -> Unit,
    onShareJson: () -> Unit,
    onFilterChange: (String) -> Unit,
    onToggleAnomalyOnlyIncluded: () -> Unit,
    onSelectSpeaker: (String?) -> Unit,
    onToggleSortByReportDate: () -> Unit,
    onToggleInclude: (String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onMarkRecommendedForAi: (String, Boolean) -> Unit,
    onEditEntry: (String, LocalDate?, String, Boolean) -> Unit
) {
    var editingEntry by remember { mutableStateOf<LogEntry?>(null) }
    var showSpeakerMenu by remember { mutableStateOf(false) }
    var showAiPreviewDialog by remember { mutableStateOf(false) }

    val unlockedEntries = remember(state.entries) {
        state.entries.filter { !it.locked }
    }

    val aiCandidates = remember(unlockedEntries) {
        unlockedEntries.filter { it.recommendedForAi && !it.aiChecked }
    }

    val displayed = remember(
        unlockedEntries,
        state.filterMode,
        state.anomalyOnlyIncluded,
        state.selectedSpeaker,
        state.sortByReportDate
    ) {
        val bySpeaker = if (state.selectedSpeaker == null) {
            unlockedEntries
        } else {
            unlockedEntries.filter { it.speaker == state.selectedSpeaker }
        }
        val filtered = when (state.filterMode) {
            "anomaly" -> bySpeaker.filter {
                it.anomalyReason != null && (!state.anomalyOnlyIncluded || it.included)
            }
            "recommended" -> bySpeaker.filter { it.recommendedForAi }
            "included" -> bySpeaker.filter { it.included }
            "excluded" -> bySpeaker.filter { !it.included }
            else -> bySpeaker
        }
        if (state.sortByReportDate && state.filterMode == "included") {
            filtered.sortedWith(compareBy<LogEntry>({ it.reportDate ?: it.uploadDate }, { it.uploadDate }, { it.uploadTime }))
        } else {
            filtered
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onImportTxt,
                enabled = !state.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Text("匯入 LINE .txt")
            }
            OutlinedButton(
                onClick = { showAiPreviewDialog = true },
                enabled = !state.isBusy && aiCandidates.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                Text(" AI 校正 (${aiCandidates.size})")
            }
        }

        if (state.entries.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onShareXlsx,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(2f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    val scopeLabel = state.selectedSpeaker?.let { "僅 $it" } ?: "全部業務"
                    Text("分享 .xlsx（$scopeLabel · ${state.exportCandidates().size} 筆）", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onShareJson,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("分享 .json")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = state.filterMode == "all",
                    onClick = { onFilterChange("all") },
                    label = { Text("全部 (${unlockedEntries.size})") }
                )
                FilterChip(
                    selected = state.filterMode == "anomaly",
                    onClick = { onFilterChange("anomaly") },
                    label = { Text("⚠️ 異常 (${unlockedEntries.count { it.anomalyReason != null }})") }
                )
                FilterChip(
                    selected = state.filterMode == "recommended",
                    onClick = { onFilterChange("recommended") },
                    label = { Text("推薦校正 (${unlockedEntries.count { it.recommendedForAi }})") }
                )
                FilterChip(
                    selected = state.filterMode == "included",
                    onClick = { onFilterChange("included") },
                    label = { Text("將匯出 (${unlockedEntries.count { it.included && (state.selectedSpeaker == null || it.speaker == state.selectedSpeaker) }})") }
                )
                FilterChip(
                    selected = state.filterMode == "excluded",
                    onClick = { onFilterChange("excluded") },
                    label = { Text("僅看未勾選 (${unlockedEntries.count { !it.included }})") }
                )
                if (state.filterMode == "anomaly") {
                    FilterChip(
                        selected = state.anomalyOnlyIncluded,
                        onClick = onToggleAnomalyOnlyIncluded,
                        label = { Text("僅看已預勾") }
                    )
                }
                if (state.filterMode == "included") {
                    FilterChip(
                        selected = state.sortByReportDate,
                        onClick = onToggleSortByReportDate,
                        label = { Text("依回報日期排序") }
                    )
                }
                Box {
                    FilterChip(
                        selected = state.selectedSpeaker != null,
                        onClick = { showSpeakerMenu = true },
                        label = { Text("業務：${state.selectedSpeaker ?: "全部"}") }
                    )
                    DropdownMenu(
                        expanded = showSpeakerMenu,
                        onDismissRequest = { showSpeakerMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("全部業務") },
                            onClick = {
                                onSelectSpeaker(null)
                                showSpeakerMenu = false
                            }
                        )
                        state.availableSpeakers.forEach { sp ->
                            val isDone = sp in state.completedSpeakers
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isDone) "✓ $sp" else sp,
                                        color = if (isDone) {
                                            if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)
                                        } else {
                                            Color.Unspecified
                                        }
                                    )
                                },
                                onClick = {
                                    onSelectSpeaker(sp)
                                    showSpeakerMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        if (displayed.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "請點擊上方「匯入 LINE .txt」選擇匯出的聊天紀錄，或直接從 LINE 按「分享」至此 App。",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(displayed, key = { it.id }) { item ->
                    val isAnomaly = item.anomalyReason != null
                    val isRecommendedMode = state.filterMode == "recommended"
                    val triggerThreshold = 0.5f
                    var swipeProgress by remember(item.id) { mutableFloatStateOf(0f) }
                    val dismissState = rememberSwipeToDismissBoxState(
                        positionalThreshold = { it * triggerThreshold },
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.Settled) return@rememberSwipeToDismissBoxState true
                            if (swipeProgress < triggerThreshold) return@rememberSwipeToDismissBoxState false
                            when (value) {
                                SwipeToDismissBoxValue.StartToEnd -> {
                                    if (isRecommendedMode) {
                                        onMarkRecommendedForAi(item.id, false)
                                    } else {
                                        onDeleteEntry(item.id)
                                    }
                                    true
                                }
                                SwipeToDismissBoxValue.EndToStart -> {
                                    if (!isRecommendedMode) {
                                        onMarkRecommendedForAi(item.id, true)
                                    }
                                    false
                                }
                                else -> false
                            }
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromEndToStart = !isRecommendedMode,
                        backgroundContent = {
                            val dir = dismissState.dismissDirection
                            val progress = if (dir != SwipeToDismissBoxValue.Settled) {
                                dismissState.progress.coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            swipeProgress = progress
                            val showIcon = progress >= triggerThreshold
                            val bgColor = when (dir) {
                                SwipeToDismissBoxValue.StartToEnd ->
                                    if (isRecommendedMode) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.errorContainer
                                SwipeToDismissBoxValue.EndToStart ->
                                    MaterialTheme.colorScheme.primaryContainer
                                else -> Color.Transparent
                            }
                            val align = if (dir == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bgColor)
                                    .padding(horizontal = 20.dp),
                                contentAlignment = align
                            ) {
                                when (dir) {
                                    SwipeToDismissBoxValue.StartToEnd -> {
                                        if (isRecommendedMode) {
                                            Text(
                                                text = "取消校正標記",
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else {
                                            Crossfade(targetState = showIcon, label = "deleteSwipe") { isIcon ->
                                                if (isIcon) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = "刪除",
                                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.size(28.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        text = "刪除",
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    SwipeToDismissBoxValue.EndToStart -> {
                                        Crossfade(targetState = showIcon, label = "aiSwipe") { isIcon ->
                                            if (isIcon) {
                                                Icon(
                                                    imageVector = Icons.Default.AutoAwesome,
                                                    contentDescription = "推薦校正",
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = "校正",
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    else -> {}
                                }
                            }
                        }
                    ) {
                        val cardBg = when {
                            !item.included -> MaterialTheme.colorScheme.surfaceVariant
                            isAnomaly -> MaterialTheme.colorScheme.surfaceContainerHigh
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = cardBg),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingEntry = item }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Checkbox(
                                    checked = item.included,
                                    onCheckedChange = { onToggleInclude(item.id) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    val rDateStr = item.reportDate?.toString() ?: "未指定"
                                    Text(
                                        text = "${item.speaker} ｜ 上傳 ${item.uploadDate} ${item.uploadTime} → 回報 $rDateStr",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (item.recommendedForAi) {
                                        Text(
                                            text = "★ 推薦校正",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    item.anomalyReason?.let { reason ->
                                        Text(
                                            text = "⚠️ $reason",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Text(
                                        text = item.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAiPreviewDialog) {
        var selectedIds by remember(aiCandidates) {
            mutableStateOf(aiCandidates.map { it.id }.toSet())
        }
        AlertDialog(
            onDismissRequest = { showAiPreviewDialog = false },
            title = { Text("AI 校正預覽（已選 ${selectedIds.size} / ${aiCandidates.size} 筆）") },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(aiCandidates, key = { it.id }) { item ->
                        val checked = item.id in selectedIds
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.speaker} · ${item.uploadDate} ${item.uploadTime}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val tag = listOfNotNull(
                                        if (item.recommendedForAi) "推薦校正" else null,
                                        item.anomalyReason
                                    ).joinToString("；")
                                    if (tag.isNotBlank()) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Text(
                                        text = item.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAiPreviewDialog = false
                        onRunAi(selectedIds)
                    },
                    enabled = selectedIds.isNotEmpty()
                ) {
                    Text("確認送出校正")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiPreviewDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    editingEntry?.let { entry ->
        EditEntryDialog(
            entry = entry,
            onDismiss = { editingEntry = null },
            onSave = { newDate, newContent, newIncluded ->
                onEditEntry(entry.id, newDate, newContent, newIncluded)
                editingEntry = null
            }
        )
    }
}

private fun parseFlexibleDate(raw: String, defaultYear: Int): LocalDate? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    runCatching { return LocalDate.parse(clean) }
    val fullMatch = Regex("""^(\d{4})[/\-.](\d{1,2})[/\-.](\d{1,2})$""").matchEntire(clean)
    if (fullMatch != null) {
        return runCatching {
            LocalDate.of(
                fullMatch.groupValues[1].toInt(),
                fullMatch.groupValues[2].toInt(),
                fullMatch.groupValues[3].toInt()
            )
        }.getOrNull()
    }
    val shortMatch = Regex("""^(\d{1,2})[/\-.](\d{1,2})$""").matchEntire(clean)
    if (shortMatch != null) {
        return runCatching {
            LocalDate.of(
                defaultYear,
                shortMatch.groupValues[1].toInt(),
                shortMatch.groupValues[2].toInt()
            )
        }.getOrNull()
    }
    return null
}

@Composable
private fun EditEntryDialog(
    entry: LogEntry,
    onDismiss: () -> Unit,
    onSave: (LocalDate?, String, Boolean) -> Unit
) {
    var dateText by remember(entry) { mutableStateOf(entry.reportDate?.toString().orEmpty()) }
    var contentText by remember(entry) { mutableStateOf(entry.content) }
    var included by remember(entry) { mutableStateOf(entry.included) }
    var dateError by remember(entry) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("編輯日誌：${entry.speaker}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dateText,
                    onValueChange = {
                        dateText = it
                        dateError = false
                    },
                    label = { Text("回報日期 (YYYY-MM-DD 或 MM/DD)") },
                    isError = dateError,
                    supportingText = if (dateError) {
                        { Text("日期格式不正確，請輸入如 2026-11-18 或 11/18") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contentText,
                    onValueChange = { contentText = it },
                    label = { Text("日誌內容") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = included, onCheckedChange = { included = it })
                    Text("匯出至 Excel")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val trimmed = dateText.trim()
                if (trimmed.isEmpty()) {
                    onSave(null, contentText, included)
                } else {
                    val parsed = parseFlexibleDate(trimmed, entry.uploadDate.year)
                    if (parsed != null) {
                        onSave(parsed, contentText, included)
                    } else {
                        dateError = true
                    }
                }
            }) {
                Text("儲存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun BlacklistTab(
    blacklist: BlacklistConfig,
    onImportBlacklist: () -> Unit,
    onSaveBlacklist: (BlacklistConfig) -> Unit
) {
    var speakersText by remember(blacklist) { mutableStateOf(blacklist.blockedSpeakers.joinToString("\n")) }
    var exactText by remember(blacklist) { mutableStateOf(blacklist.blockedExactContents.joinToString("\n")) }
    var prefixText by remember(blacklist) { mutableStateOf(blacklist.blockedPrefixes.joinToString("\n")) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(onClick = onImportBlacklist, modifier = Modifier.fillMaxWidth()) {
            Text("從外部匯入 blacklist.txt")
        }
        OutlinedTextField(
            value = speakersText,
            onValueChange = { speakersText = it },
            label = { Text("忽略發言者（每行一人）") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = prefixText,
            onValueChange = { prefixText = it },
            label = { Text("忽略開頭前綴（每行一項，如 車進、車出）") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = exactText,
            onValueChange = { exactText = it },
            label = { Text("完全比對忽略詞（每行一項）") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onSaveBlacklist(
                    BlacklistConfig(
                        blockedSpeakers = speakersText.lines().map { it.trim() }.filter { it.isNotEmpty() },
                        blockedExactContents = exactText.lines().map { it.trim() }.filter { it.isNotEmpty() },
                        blockedPrefixes = prefixText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    )
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("儲存黑名單")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTab(
    state: SquadLogUiState,
    onSaveApi: (String, String) -> Unit,
    onExportTxt: () -> Unit,
    onExportJson: () -> Unit,
    onLockAllLogs: () -> Unit,
    onUnlockAllLogs: () -> Unit,
    onSetLockInRange: (LocalDate, LocalDate, Boolean) -> Unit,
    onClearAllLogs: () -> Unit,
    onClearLogsInRange: (LocalDate, LocalDate) -> Unit
) {
    var apiKey by remember(state.geminiApiKey) { mutableStateOf(state.geminiApiKey) }
    var model by remember(state.selectedModel) { mutableStateOf(state.selectedModel) }
    var showKey by remember { mutableStateOf(false) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var lockStartText by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var lockEndText by remember { mutableStateOf(LocalDate.now().toString()) }
    var clearStartText by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var clearEndText by remember { mutableStateOf(LocalDate.now().toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gemini AI 語意校正設定（選填）", fontWeight = FontWeight.Bold)
                Text(
                    text = "僅針對本地規則引擎標記為「⚠️ 異常」的訊息送出判讀，用於處理忘記寫日期、打錯日期、一次補多日或過濾業務閒聊。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini API Key") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showKey = !showKey }) {
                            Text(if (showKey) "隱藏" else "顯示")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("模型 ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.5-flash").forEach { m ->
                        FilterChip(selected = model == m, onClick = { model = m }, label = { Text(m) })
                    }
                }
                Button(onClick = { onSaveApi(apiKey, model) }, modifier = Modifier.fillMaxWidth()) {
                    Text("儲存 AI 設定")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("格式匯出", fontWeight = FontWeight.Bold)
                OutlinedButton(
                    onClick = onExportJson,
                    enabled = state.entries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("儲存 .json（供唯讀版匯入）")
                }
                OutlinedButton(
                    onClick = onExportTxt,
                    enabled = state.entries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("匯出舊版相容 output.txt")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val lockedCount = state.entries.count { it.locked }
                Text("鎖檔與解鎖管理（已鎖定 $lockedCount / ${state.entries.size} 筆）", fontWeight = FontWeight.Bold)
                Text(
                    "已鎖定之紀錄將不顯示於「日誌整理」頁，僅可在「月曆預覽」唯讀查看。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lockStartText,
                        onValueChange = { lockStartText = it },
                        label = { Text("起始日期") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lockEndText,
                        onValueChange = { lockEndText = it },
                        label = { Text("結束日期") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                val lockStartParsed = runCatching { LocalDate.parse(lockStartText.trim()) }.getOrNull()
                val lockEndParsed = runCatching { LocalDate.parse(lockEndText.trim()) }.getOrNull()
                val lockRangeValid = state.entries.isNotEmpty() &&
                    lockStartParsed != null &&
                    lockEndParsed != null &&
                    !lockEndParsed.isBefore(lockStartParsed)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (lockStartParsed != null && lockEndParsed != null) {
                                onSetLockInRange(lockStartParsed, lockEndParsed, true)
                            }
                        },
                        enabled = lockRangeValid,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("鎖定區間")
                    }
                    OutlinedButton(
                        onClick = {
                            if (lockStartParsed != null && lockEndParsed != null) {
                                onSetLockInRange(lockStartParsed, lockEndParsed, false)
                            }
                        },
                        enabled = lockRangeValid,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("解鎖區間")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onLockAllLogs,
                        enabled = state.entries.any { !it.locked },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("全部鎖定")
                    }
                    OutlinedButton(
                        onClick = onUnlockAllLogs,
                        enabled = state.entries.any { it.locked },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("全部解鎖")
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("儲存紀錄管理（目前共 ${state.entries.size} 筆）", fontWeight = FontWeight.Bold)
                Text(
                    "已匯入與編輯之紀錄會自動永久儲存於 App 內。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = clearStartText,
                        onValueChange = { clearStartText = it },
                        label = { Text("起始日期") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = clearEndText,
                        onValueChange = { clearEndText = it },
                        label = { Text("結束日期") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                val startParsed = runCatching { LocalDate.parse(clearStartText.trim()) }.getOrNull()
                val endParsed = runCatching { LocalDate.parse(clearEndText.trim()) }.getOrNull()
                OutlinedButton(
                    onClick = {
                        if (startParsed != null && endParsed != null && !endParsed.isBefore(startParsed)) {
                            onClearLogsInRange(startParsed, endParsed)
                        }
                    },
                    enabled = state.entries.isNotEmpty() && startParsed != null && endParsed != null && !endParsed.isBefore(startParsed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("清除指定日期區間紀錄")
                }
                OutlinedButton(
                    onClick = { showClearAllConfirm = true },
                    enabled = state.entries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("清空全部儲存紀錄", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text("確認清空紀錄") },
            text = { Text("確定要刪除 App 內所有已儲存的 ${state.entries.size} 筆日誌紀錄嗎？此動作無法復原。") },
            confirmButton = {
                Button(onClick = {
                    onClearAllLogs()
                    showClearAllConfirm = false
                }) {
                    Text("確認清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

private enum class DayReportStatus {
    NORMAL,
    DELAYED,
    MISSING,
    ALL_MISSING,
    HOLIDAY_NONE,
    HOLIDAY_REPORTED,
    FUTURE
}

private fun parseUploadTime(uploadTime: String): LocalTime {
    val parts = uploadTime.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    return LocalTime.of(h, m)
}

@Composable
private fun CalendarPreviewTab(
    state: SquadLogUiState,
    darkTheme: Boolean,
    onSelectSpeaker: (String?) -> Unit,
    onToggleInclude: (String) -> Unit,
    onEditEntry: (String, LocalDate?, String, Boolean) -> Unit,
    onMergeWithPrevious: (String, String) -> Unit,
    onMarkAsLeave: (String, LocalDate) -> Unit
) {
    val speakers = state.availableSpeakers
    if (state.entries.isEmpty() || speakers.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "尚未匯入 LINE 對話紀錄，請先至「日誌整理」分頁匯入 .txt。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val activeSpeaker = state.calendarSpeaker?.takeIf { it in speakers } ?: speakers.first()
    var showSpeakerMenu by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<LogEntry?>(null) }

    val speakerLogs = remember(state.entries, activeSpeaker) {
        state.entries
            .filter { it.included && it.speaker == activeSpeaker && it.reportDate != null }
            .groupBy { it.reportDate!! }
            .mapValues { (_, list) ->
                list.sortedWith(compareBy<LogEntry>({ it.uploadDate }, { it.uploadTime }))
            }
    }

    val defaultMonth = remember(speakerLogs, state.entries) {
        val latest = speakerLogs.keys.maxOrNull()
            ?: state.entries.maxOfOrNull { it.reportDate ?: it.uploadDate }
            ?: LocalDate.now()
        YearMonth.from(latest)
    }

    var displayedMonth by remember(activeSpeaker) {
        mutableStateOf(defaultMonth)
    }
    var selectedDate by remember(activeSpeaker, displayedMonth) {
        mutableStateOf<LocalDate?>(
            speakerLogs.keys
                .filter { YearMonth.from(it) == displayedMonth }
                .maxOrNull() ?: displayedMonth.atDay(1)
        )
    }

    val today = LocalDate.now()
    val daysInMonth = displayedMonth.lengthOfMonth()
    val firstDayOffset = displayedMonth.atDay(1).dayOfWeek.value % 7 // Sun=0, Mon=1, ..., Sat=6
    val datesWithAnyReport = remember(state.entries) {
        state.entries
            .filter { it.included && it.reportDate != null }
            .map { it.reportDate!! }
            .toSet()
    }

    fun statusFor(date: LocalDate): DayReportStatus {
        val logs = speakerLogs[date].orEmpty()
        val isHoliday = TaiwanHolidays.isHoliday(date)
        if (isHoliday) {
            return if (logs.isNotEmpty()) DayReportStatus.HOLIDAY_REPORTED else DayReportStatus.HOLIDAY_NONE
        }
        if (logs.isEmpty()) {
            if (date.isAfter(today)) return DayReportStatus.FUTURE
            return if (date !in datesWithAnyReport) DayReportStatus.ALL_MISSING else DayReportStatus.MISSING
        }
        val first = logs.first()
        val submitDt = first.uploadDate.atTime(parseUploadTime(first.uploadTime))
        val deadline = date.plusDays(1).atTime(1, 0)
        return if (submitDt.isAfter(deadline)) DayReportStatus.DELAYED else DayReportStatus.NORMAL
    }

    val monthStatuses = remember(displayedMonth, speakerLogs, datesWithAnyReport) {
        (1..daysInMonth).map { day ->
            val date = displayedMonth.atDay(day)
            date to statusFor(date)
        }
    }
    val normalCount = monthStatuses.count { it.second == DayReportStatus.NORMAL }
    val delayedCount = monthStatuses.count { it.second == DayReportStatus.DELAYED }
    val missingCount = monthStatuses.count { it.second == DayReportStatus.MISSING || it.second == DayReportStatus.ALL_MISSING }
    val holidayReportedCount = monthStatuses.count { it.second == DayReportStatus.HOLIDAY_REPORTED }

    val normalBg = if (darkTheme) Color(0xFF1B5E20) else Color(0xFFC8E6C9)
    val normalFg = if (darkTheme) Color(0xFFA5D6A7) else Color(0xFF1B5E20)
    val delayedBg = if (darkTheme) Color(0xFF5D4200) else Color(0xFFFFF9C4)
    val delayedFg = if (darkTheme) Color(0xFFFFE082) else Color(0xFF795500)
    val missingBg = if (darkTheme) Color(0xFF691818) else Color(0xFFFFCDD2)
    val missingFg = if (darkTheme) Color(0xFFEF9A9A) else Color(0xFFB71C1C)
    val allMissingBg = if (darkTheme) Color(0xFF3E3838) else Color(0xFFDCD6D6)
    val allMissingFg = if (darkTheme) Color(0xFFB0A6A6) else Color(0xFF6D6262)
    val holidayReportedBg = if (darkTheme) Color(0xFF01579B) else Color(0xFF81D4FA)
    val holidayReportedFg = if (darkTheme) Color(0xFFE1F5FE) else Color(0xFF013A63)
    val holidayNoneBg = if (darkTheme) Color(0xFF373A40) else Color(0xFFE0E0E0)
    val holidayNoneFg = if (darkTheme) Color(0xFF9EA3AE) else Color(0xFF616161)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Speaker selector + Month navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                OutlinedButton(onClick = { showSpeakerMenu = true }) {
                    Text("業務：$activeSpeaker", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(
                    expanded = showSpeakerMenu,
                    onDismissRequest = { showSpeakerMenu = false }
                ) {
                    speakers.forEach { sp ->
                        val isDone = sp in state.completedSpeakers
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isDone) "✓ $sp" else sp,
                                    color = if (isDone) {
                                        if (darkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
                                    } else {
                                        Color.Unspecified
                                    }
                                )
                            },
                            onClick = {
                                onSelectSpeaker(sp)
                                showSpeakerMenu = false
                            }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "上個月")
                }
                Text(
                    "${displayedMonth.year} 年 ${displayedMonth.monthValue} 月",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "下個月")
                }
            }
        }

        // Legend & counts
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendBadge(color = normalBg, textColor = normalFg, label = "正常 $normalCount", modifier = Modifier.weight(1f))
            LegendBadge(color = delayedBg, textColor = delayedFg, label = "延遲 $delayedCount", modifier = Modifier.weight(1f))
            LegendBadge(color = missingBg, textColor = missingFg, label = "未報 $missingCount", modifier = Modifier.weight(1f))
            LegendBadge(color = holidayReportedBg, textColor = holidayReportedFg, label = "假日 $holidayReportedCount", modifier = Modifier.weight(1f))
        }

        val rangeCutoff = state.completedMaxDates[activeSpeaker]
        if (rangeCutoff != null) {
            Text(
                text = "低光：舊資料 (≤ $rangeCutoff) · 高光：新匯入資料 (> $rangeCutoff)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Weekday headers
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("日", "一", "二", "三", "四", "五", "六").forEach { wd ->
                Text(
                    text = wd,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Calendar Grid (supports left/right swipe to switch months)
        var horizontalDrag by remember { mutableFloatStateOf(0f) }
        val totalSlots = firstDayOffset + daysInMonth
        val rows = (totalSlots + 6) / 7
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(displayedMonth) {
                    detectHorizontalDragGestures(
                        onDragStart = { horizontalDrag = 0f },
                        onHorizontalDrag = { _, dragAmount -> horizontalDrag += dragAmount },
                        onDragCancel = { horizontalDrag = 0f },
                        onDragEnd = {
                            if (horizontalDrag > 80f) {
                                displayedMonth = displayedMonth.minusMonths(1)
                            } else if (horizontalDrag < -80f) {
                                displayedMonth = displayedMonth.plusMonths(1)
                            }
                            horizontalDrag = 0f
                        }
                    )
                },
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until 7) {
                        val slot = r * 7 + c
                        val dayNum = slot - firstDayOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val date = displayedMonth.atDay(dayNum)
                            val status = statusFor(date)
                            val dayLogs = speakerLogs[date].orEmpty()
                            val isSelected = selectedDate == date
                            val baseBg = when (status) {
                                DayReportStatus.NORMAL -> normalBg
                                DayReportStatus.DELAYED -> delayedBg
                                DayReportStatus.MISSING -> missingBg
                                DayReportStatus.ALL_MISSING -> allMissingBg
                                DayReportStatus.HOLIDAY_REPORTED -> holidayReportedBg
                                DayReportStatus.HOLIDAY_NONE -> holidayNoneBg
                                DayReportStatus.FUTURE -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }
                            val baseFg = when (status) {
                                DayReportStatus.NORMAL -> normalFg
                                DayReportStatus.DELAYED -> delayedFg
                                DayReportStatus.MISSING -> missingFg
                                DayReportStatus.ALL_MISSING -> allMissingFg
                                DayReportStatus.HOLIDAY_REPORTED -> holidayReportedFg
                                DayReportStatus.HOLIDAY_NONE -> holidayNoneFg
                                DayReportStatus.FUTURE -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val isOldRange = rangeCutoff != null && !date.isAfter(rangeCutoff)
                            val isNewRange = rangeCutoff != null && date.isAfter(rangeCutoff) && status != DayReportStatus.FUTURE
                            val bg = if (isOldRange) baseBg.copy(alpha = 0.45f) else baseBg
                            val fg = if (isOldRange) baseFg.copy(alpha = 0.65f) else baseFg
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.15f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .then(
                                        when {
                                            isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                            isNewRange -> Modifier.border(1.dp, fg.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                            else -> Modifier
                                        }
                                    )
                                    .clickable { selectedDate = date }
                                    .padding(2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val hasInferredDate = dayLogs.any {
                                    it.anomalyReason?.contains("時間推測") == true || it.anomalyReason?.contains("未寫日期") == true
                                }
                                val dayLabel = when {
                                    status == DayReportStatus.ALL_MISSING -> "$dayNum*"
                                    hasInferredDate -> "$dayNum•"
                                    else -> dayNum.toString()
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = dayLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = fg
                                    )
                                    if (dayLogs.size > 1) {
                                        Text(
                                            text = "×${dayLogs.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1.15f))
                        }
                    }
                }
            }
        }

        // Selected Date Details
        val detailDate = selectedDate
        if (detailDate != null) {
            val logs = speakerLogs[detailDate].orEmpty()
            val status = statusFor(detailDate)
            val statusLabel = when (status) {
                DayReportStatus.NORMAL -> "正常回報"
                DayReportStatus.DELAYED -> "延遲回報（超過隔日 01:00）"
                DayReportStatus.MISSING -> "未回報"
                DayReportStatus.ALL_MISSING -> "全體業務未回報*"
                DayReportStatus.HOLIDAY_REPORTED -> "假日回報"
                DayReportStatus.HOLIDAY_NONE -> "假日（免回報）"
                DayReportStatus.FUTURE -> "未來日期"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$detailDate · $statusLabel",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (logs.isNotEmpty()) {
                    Text(
                        text = if (logs.size > 1) "點擊編輯 · 左右滑取消 · 上滑併入前則" else "點擊編輯日期 · 左右滑取消勾選",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (logs.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (status) {
                                DayReportStatus.MISSING -> "該日無已勾選之回報紀錄。"
                                DayReportStatus.ALL_MISSING -> "當日所有業務皆無回報紀錄。"
                                DayReportStatus.HOLIDAY_NONE -> "台灣假日／週末，未回報不計入缺交。"
                                else -> "尚未到該日期。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (status == DayReportStatus.MISSING || status == DayReportStatus.ALL_MISSING) {
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(onClick = { onMarkAsLeave(activeSpeaker, detailDate) }) {
                                Text("請假?")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(logs, key = { _, item -> item.id }) { idx, item ->
                        val submitDt = item.uploadDate.atTime(parseUploadTime(item.uploadTime))
                        val isLate = submitDt.isAfter(detailDate.plusDays(1).atTime(1, 0))
                        val isInferred = item.anomalyReason?.contains("時間推測") == true ||
                            item.anomalyReason?.contains("未寫日期") == true
                        val delayedCardBg = if (darkTheme) Color(0xFF4A3800) else Color(0xFFFFF4C2)
                        val prevItem = if (idx > 0) logs[idx - 1] else null
                        var verticalDrag by remember(item.id) { mutableFloatStateOf(0f) }
                        var calSwipeProgress by remember(item.id) { mutableFloatStateOf(0f) }
                        val dismissState = rememberSwipeToDismissBoxState(
                            positionalThreshold = { it * 0.5f },
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.Settled) return@rememberSwipeToDismissBoxState true
                                if (calSwipeProgress < 0.5f) return@rememberSwipeToDismissBoxState false
                                if (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart) {
                                    onToggleInclude(item.id)
                                    true
                                } else {
                                    false
                                }
                            }
                        )
                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = !item.locked,
                            enableDismissFromEndToStart = !item.locked,
                            backgroundContent = {
                                val isSwiping = dismissState.dismissDirection != SwipeToDismissBoxValue.Settled
                                calSwipeProgress = if (isSwiping) dismissState.progress.coerceIn(0f, 1f) else 0f
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSwiping) MaterialTheme.colorScheme.errorContainer else Color.Transparent
                                        )
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (isSwiping) {
                                        Text(
                                            "取消勾選此則回報",
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        ) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (prevItem != null && !item.locked && !prevItem.locked) {
                                            Modifier.pointerInput(item.id, prevItem.id) {
                                                detectVerticalDragGestures(
                                                    onDragStart = { verticalDrag = 0f },
                                                    onVerticalDrag = { _, dragAmount -> verticalDrag += dragAmount },
                                                    onDragCancel = { verticalDrag = 0f },
                                                    onDragEnd = {
                                                        if (verticalDrag < -60f) {
                                                            onMergeWithPrevious(prevItem.id, item.id)
                                                        }
                                                        verticalDrag = 0f
                                                    }
                                                )
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .then(
                                        if (!item.locked) Modifier.clickable { editingEntry = item } else Modifier
                                    ),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isLate) delayedCardBg else MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "上傳時間：${item.uploadDate} ${item.uploadTime}" +
                                                if (isLate) "（超過隔日 01:00）" else "（期限內）",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (item.locked) {
                                            Text(
                                                text = "🔒 已鎖定（唯讀）",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (isInferred) {
                                            Text(
                                                text = "時間推測日期",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (darkTheme) Color(0xFFFFD54F) else Color(0xFF8D4E00),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (darkTheme) Color(0xFF5D4200) else Color(0xFFFFE082))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (!item.anomalyReason.isNullOrBlank()) {
                                        Text(
                                            text = "備註：${item.anomalyReason}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Text(
                                        text = item.content,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingEntry?.let { entry ->
        EditEntryDialog(
            entry = entry,
            onDismiss = { editingEntry = null },
            onSave = { newDate, newContent, newIncluded ->
                onEditEntry(entry.id, newDate, newContent, newIncluded)
                editingEntry = null
            }
        )
    }
}

@Composable
private fun LegendBadge(
    color: Color,
    textColor: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(textColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun queryFileName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return c.getString(idx) ?: "LINE_chat.txt"
        }
    }
    return uri.lastPathSegment ?: "LINE_chat.txt"
}
