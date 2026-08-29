package com.moneybook.capture

import com.moneybook.data.model.ParseRuleEntity
import com.moneybook.data.model.TxType
import com.moneybook.data.util.Money
import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * 通知文案 → 金额/商家。纯函数，不碰数据库，方便单测。
 *
 * 规则是用户可编辑的正则，所以这里对"规则本身写错了"必须容错：
 * 正则编译不过、命名组不存在、金额解析不出来，都只是这条规则不命中，
 * 绝不能让异常冒到 [NotificationListener] 里 —— 服务崩一次，
 * 系统会把通知使用权的绑定断开，用户得手动去设置里重新开。
 *
 * 编译过的 Pattern 缓存起来，因为每条通知都要跑一遍所有规则，
 * 而 Pattern.compile 在热路径上重复调用是实打实的开销。
 */
object NotificationParser {

    /** 解析成功的结果 */
    data class Result(
        val rule: ParseRuleEntity,
        val amountCents: Long,
        val merchant: String?,
        val txType: TxType,
    )

    /** 金额上限，10 万元。超过这个数几乎必然是把订单号、卡号之类的数字当成金额了。 */
    private const val MAX_REASONABLE_CENTS = 100_000_00L

    private val patternCache = HashMap<String, Pattern?>()

    /**
     * 按 [rules] 的顺序试匹配，第一条命中的就返回。
     * 调用方（DAO）已经按 priority 排好序，这里不再排。
     */
    fun parse(title: String?, text: String, rules: List<ParseRuleEntity>): Result? {
        for (rule in rules) {
            if (!titleMatches(rule, title)) continue
            val result = applyRule(rule, text) ?: continue
            return result
        }
        return null
    }

    /** [ParseRuleEntity.titlePattern] 为空表示不限制标题 */
    private fun titleMatches(rule: ParseRuleEntity, title: String?): Boolean {
        val tp = rule.titlePattern?.takeIf { it.isNotBlank() } ?: return true
        val pattern = compile(tp) ?: return false
        return pattern.matcher(title.orEmpty()).find()
    }

    private fun applyRule(rule: ParseRuleEntity, text: String): Result? {
        val pattern = compile(rule.pattern) ?: return null
        val matcher = pattern.matcher(text)
        if (!matcher.find()) return null

        val amountCents = extractAmount(matcher) ?: return null
        if (amountCents <= 0 || amountCents > MAX_REASONABLE_CENTS) return null

        return Result(
            rule = rule,
            amountCents = amountCents,
            merchant = extractMerchant(matcher),
            txType = rule.txType,
        )
    }

    /** 取 amount 命名组。规则没写这个组，或者取到的不是数字，都算不命中。 */
    private fun extractAmount(matcher: Matcher): Long? {
        val raw = groupOrNull(matcher, GROUP_AMOUNT) ?: return null
        return Money.parseStrict(raw)
    }

    private fun extractMerchant(matcher: Matcher): String? =
        groupOrNull(matcher, GROUP_MERCHANT)?.let(::cleanMerchant)?.takeIf { it.isNotEmpty() }

    /**
     * 按名字取组。命名组不存在时 Matcher.group(name) 抛 IllegalArgumentException，
     * 而用户完全可能写一条不带 merchant 组的规则，所以这里必须接住而不是让它冒出去。
     */
    private fun groupOrNull(matcher: Matcher, name: String): String? =
        runCatching { matcher.group(name) }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * 商家名清洗。通知里的商家名常带一堆噪音：
     * 微信会加书名号，转账通知里带"的零钱"后缀，长名字被系统截断留个省略号。
     */
    private fun cleanMerchant(raw: String): String {
        var s = raw.trim()
        s = s.trim('《', '》', '“', '”', '"', '\'', '[', ']', '(', ')', '（', '）')
        s = s.removeSuffix("...").removeSuffix("…")
        for (suffix in MERCHANT_NOISE_SUFFIX) s = s.removeSuffix(suffix)
        return s.trim().take(MAX_MERCHANT_LENGTH)
    }

    /**
     * 编译并缓存。编译失败缓存 null，避免每条通知都为一条写错的规则重试编译。
     * 用户在设置页改了规则后调 [invalidateCache]。
     */
    private fun compile(regex: String): Pattern? = synchronized(patternCache) {
        if (patternCache.containsKey(regex)) return patternCache[regex]
        val compiled = try {
            Pattern.compile(regex)
        } catch (e: PatternSyntaxException) {
            null
        }
        patternCache[regex] = compiled
        compiled
    }

    /** 规则被编辑后清缓存 */
    fun invalidateCache() = synchronized(patternCache) { patternCache.clear() }

    /**
     * 给设置页的"测试规则"按钮用：校验正则能不能编译，以及有没有 amount 组。
     * 返回 null 表示没问题，否则返回给用户看的错误原因。
     */
    fun validate(regex: String): String? {
        if (regex.isBlank()) return "正则不能为空"
        val pattern = try {
            Pattern.compile(regex)
        } catch (e: PatternSyntaxException) {
            return "正则语法错误：${e.description ?: e.message}"
        }
        // 没有 amount 组的规则永远抽不出金额，提前拦下来
        if (!pattern.pattern().contains("(?<$GROUP_AMOUNT>")) {
            return "正则里必须有 (?<$GROUP_AMOUNT>...) 命名组，用来取金额"
        }
        return null
    }

    /** 设置页试跑一条规则，把结果直接展示出来 */
    fun testRule(rule: ParseRuleEntity, title: String?, text: String): Result? =
        if (titleMatches(rule, title)) applyRule(rule, text) else null

    const val GROUP_AMOUNT = "amount"
    const val GROUP_MERCHANT = "merchant"

    private const val MAX_MERCHANT_LENGTH = 24

    private val MERCHANT_NOISE_SUFFIX = listOf("的零钱", "的微信零钱", "（微信支付）", "(微信支付)")
}
