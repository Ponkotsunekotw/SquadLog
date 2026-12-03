package com.squadlog.app

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) {
        encoder.encodeString(value.toString())
    }

    override fun deserialize(decoder: Decoder): LocalDate {
        return LocalDate.parse(decoder.decodeString())
    }
}

@Serializable
data class BlacklistConfig(
    val blockedSpeakers: List<String> = listOf(
        "林千鈴(全怡)",
        "+陳國豫",
        "*lisa",
        "*SHU",
        "子晏",
        "Bunnie（宇婷媽）",
        "張凱文",
        "媽媽",
        "爸爸"
    ),
    val blockedExactContents: List<String> = listOf(
        "圖片",
        "貼圖",
        "[照片]",
        "[貼圖]",
        "[影片]",
        "[語音訊息]",
        "[檔案]",
        "已收回訊息"
    ),
    val blockedPrefixes: List<String> = listOf(
        "車進",
        "車出",
        "通話時間",
        "未接來電"
    )
)

@Serializable
data class LogEntry(
    val id: String,
    @Serializable(with = LocalDateSerializer::class)
    val uploadDate: LocalDate,
    val uploadTime: String,
    val speaker: String,
    @Serializable(with = LocalDateSerializer::class)
    val reportDate: LocalDate?,
    val content: String,
    val anomalyReason: String? = null,
    val aiChecked: Boolean = false,
    val included: Boolean = true,
    val recommendedForAi: Boolean = false,
    val locked: Boolean = false
)

@Serializable
data class ParseStats(
    val totalRawMessages: Int = 0,
    val filteredCount: Int = 0,
    val multiDaySplitCount: Int = 0,
    val outputCount: Int = 0,
    val anomalyCount: Int = 0
)

@Serializable
data class SavedLogStore(
    val sourceFileName: String = "",
    val entries: List<LogEntry> = emptyList(),
    val stats: ParseStats = ParseStats(),
    val completedSpeakers: Set<String> = emptySet(),
    @Serializable(with = LocalDateSerializer::class)
    val completedRangeCutoff: LocalDate? = null,
    val completedMaxDates: Map<String, @Serializable(with = LocalDateSerializer::class) LocalDate> = emptyMap()
)
