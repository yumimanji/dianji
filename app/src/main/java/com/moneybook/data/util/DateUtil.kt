package com.moneybook.data.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 时间换算。库里存 epoch millis，界面和预算按本地时区的自然月/自然日切。
 *
 * 统计一律用 [startOfMonth, startOfNextMonth) 这样的半开区间，
 * 不用 "月末 23:59:59.999" 这种闭区间：闭区间在毫秒边界上会漏掉最后 1ms 内的流水。
 */
object DateUtil {

    val zone: ZoneId get() = ZoneId.systemDefault()

    private val MONTH_KEY = DateTimeFormatter.ofPattern("yyyy-MM")
    private val DATE_TEXT = DateTimeFormatter.ofPattern("yyyy年M月d日")
    private val DATE_SHORT = DateTimeFormatter.ofPattern("M月d日")
    private val TIME_TEXT = DateTimeFormatter.ofPattern("HH:mm")
    private val DATE_TIME_TEXT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    /** 预算表里用的月份键 */
    fun monthKey(millis: Long = System.currentTimeMillis()): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(MONTH_KEY)

    fun monthKey(ym: YearMonth): String = ym.format(MONTH_KEY)

    /** "2026-08" → YearMonth，解析失败落到当月 */
    fun parseMonthKey(key: String): YearMonth =
        runCatching { YearMonth.parse(key, MONTH_KEY) }.getOrElse { YearMonth.now(zone) }

    fun currentMonth(): YearMonth = YearMonth.now(zone)

    /** 某月的半开区间 [start, endExclusive) */
    fun monthRange(ym: YearMonth): LongRange {
        val start = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start until end
    }

    fun monthRange(monthKey: String): LongRange = monthRange(parseMonthKey(monthKey))

    /** 某天的半开区间 */
    fun dayRange(date: LocalDate): LongRange {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start until end
    }

    /** 最近 n 个月，含当月，从旧到新。给趋势图用。 */
    fun recentMonths(n: Int, from: YearMonth = currentMonth()): List<YearMonth> =
        (n - 1 downTo 0).map { from.minusMonths(it.toLong()) }

    /** 从旧到新的 n 个月的整段区间，一次查完再在内存里分桶，避免 n 次查询 */
    fun rangeOfMonths(months: List<YearMonth>): LongRange {
        require(months.isNotEmpty()) { "months 不能为空" }
        val start = monthRange(months.first()).first
        val end = monthRange(months.last()).last + 1
        return start until end
    }

    fun toLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun toLocalDateTime(millis: Long): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    fun atStartOfDay(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    /** 保留原来那天的时分，只换日期。改流水日期时用，避免把时间抹成 00:00。 */
    fun replaceDate(millis: Long, date: LocalDate): Long {
        val time = toLocalDateTime(millis).toLocalTime()
        return date.atTime(time).atZone(zone).toInstant().toEpochMilli()
    }

    fun formatDate(millis: Long): String = toLocalDate(millis).format(DATE_TEXT)

    fun formatDateShort(millis: Long): String = toLocalDate(millis).format(DATE_SHORT)

    fun formatTime(millis: Long): String = toLocalDateTime(millis).format(TIME_TEXT)

    fun formatDateTime(millis: Long): String = toLocalDateTime(millis).format(DATE_TIME_TEXT)

    /** 导出文件名里的时间戳 */
    fun fileStamp(millis: Long = System.currentTimeMillis()): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(FILE_STAMP)

    /** 流水列表的日期分组标题：今天 / 昨天 / 8月26日 */
    fun groupLabel(millis: Long, today: LocalDate = LocalDate.now(zone)): String {
        val date = toLocalDate(millis)
        return when (date) {
            today -> "今天"
            today.minusDays(1) -> "昨天"
            today.minusDays(2) -> "前天"
            else -> if (date.year == today.year) date.format(DATE_SHORT) else date.format(DATE_TEXT)
        }
    }

    /** 这个月已经过了几天（含今天），用于预算的日均进度 */
    fun daysElapsedInMonth(ym: YearMonth = currentMonth(), today: LocalDate = LocalDate.now(zone)): Int = when {
        YearMonth.from(today) == ym -> today.dayOfMonth
        today.isAfter(ym.atEndOfMonth()) -> ym.lengthOfMonth()
        else -> 0
    }

    fun daysInMonth(ym: YearMonth = currentMonth()): Int = ym.lengthOfMonth()
}
