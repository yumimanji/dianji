package com.moneybook.data.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 金额换算。库里、内存里、计算里全程用分（Long），只在显示和用户输入的边界上转字符串。
 * 解析用 BigDecimal 而不是 toDouble()，"0.07" 这种值走 double 会得到 6.999...，乘 100 取整就少一分。
 */
object Money {

    /** 分 → "12.34"，始终两位小数 */
    fun format(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val abs = kotlin.math.abs(cents)
        return "$sign${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
    }

    /** 分 → "¥12.34" */
    fun formatWithSymbol(cents: Long): String = "¥${format(cents)}"

    /**
     * 分 → 紧凑显示，用于图表轴和卡片上的大数字。
     * 1234567 分 = 12345.67 元 → "1.23万"
     */
    fun formatCompact(cents: Long): String {
        val yuan = cents / 100.0
        val abs = kotlin.math.abs(yuan)
        return when {
            abs >= 100_000_000 -> String.format("%.2f亿", yuan / 100_000_000)
            abs >= 10_000 -> String.format("%.2f万", yuan / 10_000)
            abs >= 1 -> String.format("%.2f", yuan)
            else -> format(cents)
        }
    }

    /** 分 → 整数元，小数部分四舍五入。只给图表刻度用，不参与账目计算。 */
    fun toYuanRounded(cents: Long): Long = Math.round(cents / 100.0)

    /**
     * 用户输入的元 → 分。解析不了返回 null，由调用方决定提示还是忽略。
     * 允许前后空格、"¥"、"￥"、千分位逗号、全角句号。
     */
    fun parse(input: String): Long? {
        val cleaned = input.trim()
            .removePrefix("¥").removePrefix("￥").removePrefix("$")
            .replace(",", "")
            .replace("，", "")
            .replace("。", ".")
            .trim()
        if (cleaned.isEmpty()) return null
        return runCatching {
            BigDecimal(cleaned).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
        }.getOrNull()
    }

    /** 从通知/账单文案里抓到的数字串（已经是纯数字形态）→ 分 */
    fun parseStrict(input: String): Long? =
        runCatching {
            BigDecimal(input.trim()).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
        }.getOrNull()

    /** 占比，分母为 0 时返回 0，避免除零 */
    fun ratio(part: Long, total: Long): Float =
        if (total == 0L) 0f else (part.toDouble() / total.toDouble()).toFloat()
}
