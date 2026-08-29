package com.moneybook.capture

import android.app.Notification
import android.os.Bundle
import android.service.notification.StatusBarNotification

/**
 * 从通知里把可读文本捞出来。
 *
 * 单看 [Notification.EXTRA_TEXT] 是不够的：
 * - 微信把多条消息折叠时，正文进 [Notification.EXTRA_TEXT_LINES]，EXTRA_TEXT 只剩 "2条新消息"；
 * - 展开式通知的完整文案在 [Notification.EXTRA_BIG_TEXT]，EXTRA_TEXT 是截断版；
 * - MessagingStyle 的内容在 EXTRA_MESSAGES 里，EXTRA_TEXT 可能压根是空的。
 *
 * 所以候选文本按"越可能完整越靠前"的顺序排好，逐个拿去匹配规则；
 * 只要有一条能匹配上就算命中，不纠结它来自哪个字段。
 */
object NotificationText {

    /** 抽取结果。[candidates] 是去重后的候选文本，[dump] 用于捕获调试页。 */
    data class Extracted(
        val title: String?,
        val primaryText: String?,
        val candidates: List<String>,
        val dump: String,
    )

    fun extract(sbn: StatusBarNotification): Extracted {
        val extras: Bundle = sbn.notification?.extras ?: Bundle.EMPTY

        val title = str(extras, Notification.EXTRA_TITLE)
            ?: str(extras, Notification.EXTRA_TITLE_BIG)
        val text = str(extras, Notification.EXTRA_TEXT)
        val bigText = str(extras, Notification.EXTRA_BIG_TEXT)
        val subText = str(extras, Notification.EXTRA_SUB_TEXT)
        val summary = str(extras, Notification.EXTRA_SUMMARY_TEXT)
        val infoText = str(extras, Notification.EXTRA_INFO_TEXT)
        val lines = strArray(extras, Notification.EXTRA_TEXT_LINES)
        val messages = messageTexts(extras)

        // 完整度优先：bigText / 折叠行 / 消息体 都可能比 text 更全
        val candidates = buildList {
            addAll(messages)
            addAll(lines)
            bigText?.let(::add)
            text?.let(::add)
            // 标题里也可能带金额（"已支付 12.50 元"），单独作为一个候选
            title?.let(::add)
            subText?.let(::add)
            summary?.let(::add)
            infoText?.let(::add)
            // 标题+正文拼起来兜一手：有些文案商家在标题、金额在正文，
            // 单看任何一段都匹配不上带商家组的规则
            if (title != null && text != null) add("$title $text")
        }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        return Extracted(
            title = title,
            primaryText = bigText ?: text ?: lines.firstOrNull() ?: messages.firstOrNull(),
            candidates = candidates,
            dump = buildDump(sbn, title, text, bigText, subText, summary, infoText, lines, messages),
        )
    }

    private fun str(extras: Bundle, key: String): String? =
        extras.getCharSequence(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    private fun strArray(extras: Bundle, key: String): List<String> =
        extras.getCharSequenceArray(key)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()

    /**
     * MessagingStyle 的消息体。EXTRA_MESSAGES 是 Parcelable 数组，
     * 每个元素是个 Bundle，正文在 "text" 键上。
     * 这块结构是内部实现，字段缺失或类型变化都可能，所以整段包在 runCatching 里。
     */
    private fun messageTexts(extras: Bundle): List<String> = runCatching {
        @Suppress("DEPRECATION")
        val raw = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        raw.mapNotNull { item ->
            (item as? Bundle)?.getCharSequence("text")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        }
    }.getOrDefault(emptyList())

    /** 捕获调试页看的原始转储。漏抓时靠这段判断文案到底藏在哪个字段。 */
    private fun buildDump(
        sbn: StatusBarNotification,
        title: String?,
        text: String?,
        bigText: String?,
        subText: String?,
        summary: String?,
        infoText: String?,
        lines: List<String>,
        messages: List<String>,
    ): String = buildString {
        appendLine("pkg=${sbn.packageName}")
        appendLine("postTime=${sbn.postTime}")
        appendLine("id=${sbn.id} tag=${sbn.tag}")
        appendLine("group=${sbn.notification?.group}")
        appendLine("ongoing=${sbn.isOngoing} clearable=${sbn.isClearable}")
        append("title=").appendLine(title)
        append("text=").appendLine(text)
        append("bigText=").appendLine(bigText)
        append("subText=").appendLine(subText)
        append("summary=").appendLine(summary)
        append("infoText=").appendLine(infoText)
        appendLine("textLines=$lines")
        appendLine("messages=$messages")
    }.trim()
}
