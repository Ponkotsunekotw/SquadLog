package com.squadlog.app

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

object LineLogParser {

    private val dateHeaderRegex = Regex("""^(\d{4})[./](\d{1,2})[./](\d{1,2})(?:\s*[（(].*[）)])?$""")
    private val tabMsgRegex = Regex("""^(\d{1,2}:\d{2})\t([^\t]+)\t(.*)$""")
    private val spaceMsgRegex = Regex("""^(\d{1,2}:\d{2})\s+([^\s]+)\s+(.*)$""")

    // Matches leading date tokens like "11/18", "1/5", "11-18", "1118", "11月18日", "補11/18"
    private val leadingDateRegex = Regex(
        """^(?:補|補交|補報)?\s*(?:(\d{1,2})\s*[/\-月]\s*(\d{1,2})日?|(\d{4}))(?:\s*[（(][週星期一二三四五六日天]+[）)])?(?:\s*[:：]?\s*(.*))?$"""
    )

    private val leaveKeywords = listOf("請假", "休假", "特休", "病假", "事假", "公休", "公假", "補休", "休")
    private val workLogKeywords = listOf(
        "1.", "1、", "醫院", "公司", "補貨", "跟刀", "器械", "Call", "call",
        "叩診", "請假", "支援", "鋼板", "骨板", "交接", "開會", "手術", "建碼"
    )
    private val leadingNumberRegex = Regex("""^(\d{1,2})\s*[.、)）]""")
    private val anyNumberRegex = Regex("""(?:^|\s)(\d{1,2})\s*[.、)）]""")

    private fun extractLeadingNumber(text: String): Int? =
        leadingNumberRegex.find(text.trim())?.groupValues?.get(1)?.toIntOrNull()

    private fun extractLastNumber(text: String): Int? =
        anyNumberRegex.findAll(text).mapNotNull { it.groupValues[1].toIntOrNull() }.lastOrNull()

    fun parse(rawText: String, blacklist: BlacklistConfig): Pair<List<LogEntry>, ParseStats> {
        val lines = rawText.lines()
        val rawMsgs = mutableListOf<RawMessage>()
        var currentDate: LocalDate? = null
        var current: RawMessage? = null

        fun flushRaw() {
            current?.let { rawMsgs.add(it) }
            current = null
        }

        for (rawLine in lines) {
            val clean = rawLine.trimEnd('\r').trim()
            if (clean.isEmpty()) continue

            val headerMatch = dateHeaderRegex.matchEntire(clean)
            if (headerMatch != null) {
                flushRaw()
                val y = headerMatch.groupValues[1].toInt()
                val m = headerMatch.groupValues[2].toInt()
                val d = headerMatch.groupValues[3].toInt()
                currentDate = runCatching { LocalDate.of(y, m, d) }.getOrNull()
                continue
            }

            val tabMatch = tabMsgRegex.matchEntire(rawLine.trimEnd('\r'))
            val spaceMatch = if (tabMatch == null) spaceMsgRegex.matchEntire(clean) else null
            val msgMatch = tabMatch ?: spaceMatch
            if (msgMatch != null && currentDate != null) {
                flushRaw()
                current = RawMessage(
                    uploadDate = currentDate!!,
                    uploadTime = msgMatch.groupValues[1].padStart(5, '0'),
                    speaker = msgMatch.groupValues[2].trim(),
                    lines = mutableListOf(msgMatch.groupValues[3].trim())
                )
            } else if (current != null) {
                current!!.lines.add(clean)
            }
        }
        flushRaw()

        val latestDate = rawMsgs.maxOfOrNull { it.uploadDate }
        val effectiveMsgs = if (latestDate != null && rawMsgs.any { it.uploadDate < latestDate }) {
            rawMsgs.filter { it.uploadDate < latestDate }
        } else {
            rawMsgs
        }

        val speakerSet = blacklist.blockedSpeakers.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val exactSet = blacklist.blockedExactContents.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val prefixes = blacklist.blockedPrefixes.map { it.trim() }.filter { it.isNotEmpty() }

        var filteredCount = 0
        var multiDaySplits = 0
        val entries = mutableListOf<LogEntry>()

        for (msg in effectiveMsgs) {
            val joined = msg.lines.joinToString("\n").trim()
            if (isBlacklisted(msg.speaker, joined, speakerSet, exactSet, prefixes)) {
                filteredCount++
                continue
            }

            // Check if the message contains multiple date-headed segments (multi-day backfill)
            val segments = splitMultiDaySegments(msg.lines, msg.uploadDate)
            if (segments.size > 1) {
                multiDaySplits += (segments.size - 1)
            }

            for (seg in segments) {
                val content = seg.content.trim()
                if (content.isEmpty()) continue

                var reportDate = seg.explicitDate
                var anomaly: String? = null
                val isLeaveOrRest = leaveKeywords.any { content.contains(it) }
                val isTooShort = content.length < 10 && !isLeaveOrRest
                var shouldInclude = true

                val leadingNum = extractLeadingNumber(content)
                val prevSameDay = if (reportDate == null && leadingNum != null) {
                    entries.lastOrNull {
                        it.speaker == msg.speaker && it.uploadDate == msg.uploadDate && it.included && it.reportDate != null
                    }
                } else null
                val prevLastNum = if (prevSameDay != null) extractLastNumber(prevSameDay.content) else null
                val isContinuation = prevSameDay != null &&
                    leadingNum != null &&
                    leadingNum >= 2 &&
                    prevLastNum != null &&
                    leadingNum in (prevLastNum + 1)..(prevLastNum + 2)

                if (isContinuation) {
                    reportDate = prevSameDay!!.reportDate
                    anomaly = "疑似補充前則回報（接續第 $leadingNum 項）"
                } else if (!isLeaveOrRest && leadingNum == null) {
                    anomaly = "開頭非數字項目且非請假，判定為一般對話"
                    shouldInclude = false
                } else if (isTooShort) {
                    anomaly = "內容過短（少於10字且非請假，疑似一般對話）"
                    shouldInclude = false
                } else if (reportDate == null) {
                    val hour = msg.uploadTime.substringBefore(":").toIntOrNull() ?: 17
                    reportDate = if (hour < 17) msg.uploadDate.minusDays(1) else msg.uploadDate
                    anomaly = when {
                        hour == 0 -> "【時間推測日期】未寫日期（00:xx 凌晨補報，歸屬於前日）"
                        hour < 17 -> "【時間推測日期】未寫日期（早於17:00，推算為前日）"
                        else -> "【時間推測日期】未寫日期（17:00後，推算為當日）"
                    }
                } else {
                    val diffDays = ChronoUnit.DAYS.between(reportDate, msg.uploadDate)
                    if (diffDays < 0) {
                        anomaly = "回報日期晚於上傳日期（疑似打錯）"
                    } else if (diffDays > 7) {
                        anomaly = "回報日期落差超過 $diffDays 天"
                    }
                }

                entries.add(
                    LogEntry(
                        id = UUID.randomUUID().toString().take(8),
                        uploadDate = msg.uploadDate,
                        uploadTime = msg.uploadTime,
                        speaker = msg.speaker,
                        reportDate = reportDate,
                        content = content,
                        anomalyReason = anomaly,
                        included = shouldInclude
                    )
                )
            }
        }

        // Detect duplicate (speaker, reportDate) reports, ordered by upload timestamp
        val dupOrderMap = mutableMapOf<String, Pair<Int, Int>>()
        entries
            .filter { it.included && it.reportDate != null }
            .groupBy { it.speaker to it.reportDate }
            .values
            .filter { it.size > 1 }
            .forEach { group ->
                val sorted = group.sortedWith(compareBy<LogEntry>({ it.uploadDate }, { it.uploadTime }))
                sorted.forEachIndexed { idx, item ->
                    dupOrderMap[item.id] = (idx + 1) to sorted.size
                }
            }

        val finalEntries = entries.map { e ->
            val dupInfo = dupOrderMap[e.id]
            if (dupInfo != null) {
                val (order, total) = dupInfo
                val dupNote = if (e.anomalyReason?.startsWith("疑似補充前則回報") == true) {
                    "同日第 $order/$total 則"
                } else {
                    "同業務同日重複回報（依時間第 $order/$total 則）"
                }
                val mergedReason = if (e.anomalyReason.isNullOrBlank()) dupNote else "${e.anomalyReason}；$dupNote"
                e.copy(anomalyReason = mergedReason)
            } else {
                e
            }
        }

        val stats = ParseStats(
            totalRawMessages = rawMsgs.size,
            filteredCount = filteredCount,
            multiDaySplitCount = multiDaySplits,
            outputCount = finalEntries.size,
            anomalyCount = finalEntries.count { it.anomalyReason != null }
        )
        return finalEntries to stats
    }

    private fun isBlacklisted(
        speaker: String,
        content: String,
        speakerSet: Set<String>,
        exactSet: Set<String>,
        prefixes: List<String>
    ): Boolean {
        if (speaker in speakerSet) return true
        if (content.isBlank()) return true
        if (content in exactSet) return true
        if (prefixes.any { content.startsWith(it) }) return true
        if (content.startsWith("@") && !content.contains("\n") && content.length <= 32) return true
        if (content.endsWith("已建立記事本。") || content.endsWith("已建立相簿。")) return true
        return false
    }

    private data class Segment(val explicitDate: LocalDate?, val content: String)

    private fun splitMultiDaySegments(lines: List<String>, uploadDate: LocalDate): List<Segment> {
        val result = mutableListOf<Segment>()
        var currentDate: LocalDate? = null
        val buffer = mutableListOf<String>()

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parsed = tryParseLeadingDate(trimmed, uploadDate)
            if (parsed != null) {
                if (buffer.isNotEmpty()) {
                    result.add(Segment(currentDate, buffer.joinToString(" ")))
                    buffer.clear()
                }
                currentDate = parsed.first
                if (parsed.second.isNotBlank()) {
                    buffer.add(parsed.second)
                }
            } else {
                buffer.add(trimmed)
            }
        }
        if (buffer.isNotEmpty() || currentDate != null) {
            result.add(Segment(currentDate, buffer.joinToString(" ")))
        }
        return if (result.isEmpty()) listOf(Segment(null, lines.joinToString(" "))) else result
    }

    private fun tryParseLeadingDate(line: String, uploadDate: LocalDate): Pair<LocalDate, String>? {
        val m = leadingDateRegex.matchEntire(line) ?: return null
        val month: Int
        val day: Int
        if (m.groupValues[1].isNotEmpty() && m.groupValues[2].isNotEmpty()) {
            month = m.groupValues[1].toInt()
            day = m.groupValues[2].toInt()
        } else if (m.groupValues[3].isNotEmpty()) {
            val four = m.groupValues[3]
            month = four.substring(0, 2).toInt()
            day = four.substring(2, 4).toInt()
        } else {
            return null
        }

        if (month !in 1..12 || day !in 1..31) return null
        // Handle Dec reports uploaded in early Jan
        var year = uploadDate.year
        if (uploadDate.monthValue == 1 && month == 12) {
            year -= 1
        }
        val dt = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        return dt to m.groupValues[4].trim()
    }

    private data class RawMessage(
        val uploadDate: LocalDate,
        val uploadTime: String,
        val speaker: String,
        val lines: MutableList<String>
    )
}
