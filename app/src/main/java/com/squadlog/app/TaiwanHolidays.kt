package com.squadlog.app

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay

object TaiwanHolidays {

    private val fixedHolidays = setOf(
        MonthDay.of(1, 1),   // 元旦
        MonthDay.of(2, 28),  // 和平紀念日
        MonthDay.of(4, 4),   // 兒童節
        MonthDay.of(4, 5),   // 清明節
        MonthDay.of(5, 1),   // 勞動節
        MonthDay.of(9, 28),  // 教師節
        MonthDay.of(10, 10), // 國慶日
        MonthDay.of(10, 25), // 台灣光復節
        MonthDay.of(12, 25)  // 行憲紀念日
    )

    private val yearSpecificHolidays: Set<LocalDate> = buildSet {
        // 2025 年（農曆、補假、連假）
        (25..31).forEach { add(LocalDate.of(2025, 1, it)) } // 春節
        add(LocalDate.of(2025, 2, 1))
        add(LocalDate.of(2025, 2, 2))
        add(LocalDate.of(2025, 4, 3))  // 兒童/清明補假
        add(LocalDate.of(2025, 5, 30)) // 端午補假
        add(LocalDate.of(2025, 5, 31)) // 端午節
        add(LocalDate.of(2025, 9, 29)) // 教師節補假
        add(LocalDate.of(2025, 10, 6)) // 中秋節
        add(LocalDate.of(2025, 10, 24)) // 光復節補假

        // 2026 年（農曆、補假、連假）
        (14..22).forEach { add(LocalDate.of(2026, 2, it)) } // 春節
        add(LocalDate.of(2026, 2, 27)) // 228 補假
        add(LocalDate.of(2026, 4, 3))  // 兒童節補假
        add(LocalDate.of(2026, 4, 6))  // 清明節補假
        add(LocalDate.of(2026, 6, 19)) // 端午節
        add(LocalDate.of(2026, 9, 25)) // 中秋節
        add(LocalDate.of(2026, 10, 9)) // 國慶日補假
        add(LocalDate.of(2026, 10, 26)) // 光復節補假
    }

    fun isHoliday(date: LocalDate): Boolean {
        if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) {
            return true
        }
        if (MonthDay.from(date) in fixedHolidays) {
            return true
        }
        return date in yearSpecificHolidays
    }
}
