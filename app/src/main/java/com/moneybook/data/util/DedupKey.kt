package com.moneybook.data.util

import com.moneybook.data.model.TxType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 对账去重。解决两件不同的事，别混在一起看：
 *
 * 1. **同一份 CSV 导入两次** —— 微信/支付宝账单里有"交易单号"，全局唯一且稳定，
 *    用 [ofOrderId] 生成强键存进 `transactions.dedupKey`，第二次导入直接按键跳过。
 *
 * 2. **CSV 里的某笔 == 通知已经记过的某笔** —— 通知里没有交易单号，只有金额和时间，
 *    而且通知时间和账单时间往往差几秒到几分钟。这种情况没法靠等值判断，
 *    先用 [coarse] 的"天桶"把候选缩到当天同金额同类型的几笔，
 *    再用 [MATCH_WINDOW_MILLIS] 的时间容差挑出真正重复的那笔。
 *
 * 所以 [coarse] 只是个索引前缀，不是唯一键，绝不能拿它当唯一约束。
 */
object DedupKey {

    /** CSV 行和通知记录被认为是同一笔的最大时间差 */
    const val MATCH_WINDOW_MILLIS: Long = 10 * 60 * 1000L

    private val DAY = DateTimeFormatter.ofPattern("yyyyMMdd")

    /** 账单导出的交易单号，最可靠。[channel] 用 "wechat" / "alipay" 区分来源。 */
    fun ofOrderId(channel: String, orderId: String): String = "oid:$channel:${orderId.trim()}"

    /**
     * 天桶键：类型 + 金额 + 本地日期。
     * 同一天同金额同类型的流水会共享这个键，靠它把对账候选从全表缩到几行。
     */
    fun coarse(type: TxType, amountCents: Long, occurredAt: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val day = Instant.ofEpochMilli(occurredAt).atZone(zone).format(DAY)
        return "day:${type.name}:$amountCents:$day"
    }

    /** 是不是强键（交易单号）。强键可以直接判重，天桶键不行。 */
    fun isStrong(key: String?): Boolean = key != null && key.startsWith("oid:")

    /** 时间差是否落在容差窗口内 */
    fun withinWindow(a: Long, b: Long): Boolean = kotlin.math.abs(a - b) <= MATCH_WINDOW_MILLIS

    /**
     * 通知捕获的去重指纹，用在 `capture.fingerprint`。
     * 微信一条通知可能被 onNotificationPosted 回调好几次（内容更新、分组变化都会触发），
     * 这里把包名+文案+金额+分钟级时间拼起来，短时间内重复回调就落到同一个指纹上。
     */
    fun captureFingerprint(packageName: String, text: String?, amountCents: Long, postedAt: Long): String {
        val minute = postedAt / 60_000L
        return "$packageName|${text?.trim().orEmpty()}|$amountCents|$minute"
    }
}
