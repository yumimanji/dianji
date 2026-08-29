package com.moneybook.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 分类。支出和收入各一套，用 [type] 区分。
 * [isSystem] 标记内置分类，内置分类不允许删除，只允许改名和改图标。
 */
@Entity(
    tableName = "category",
    indices = [Index("type"), Index("sortOrder")],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TxType,
    /** Material 图标名，渲染时映射到 icons.extended 里的图标 */
    val icon: String,
    /** ARGB 色值 */
    val color: Int,
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
    val archived: Boolean = false,
)

/**
 * 账户。微信 / 支付宝 / 银行卡 / 现金。
 * [balance] 只是个参考值，本地自用不做强对账，避免每笔都要维护余额的负担。
 */
@Entity(tableName = "account", indices = [Index("sortOrder")])
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: AccountKind,
    /** 单位：分 */
    val balance: Long = 0,
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
    val archived: Boolean = false,
)

/**
 * 流水。金额一律用分存 [amountCents]，绝不用浮点，避免累加漂移。
 *
 * [occurredAt] 是消费发生时间（epoch millis），统计按它走。
 * [createdAt] 是入库时间，只用于排查。
 *
 * [dedupKey] 是对账去重的关键：CSV 导入时用它判断这笔是不是通知已经记过了。
 * 规则见 DedupKey.kt。
 */
@Entity(
    tableName = "transactions",
    indices = [
        Index("occurredAt"),
        Index("categoryId"),
        Index("accountId"),
        Index("dedupKey"),
        Index("source"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    /** 单位：分，永远为正数。支出/收入靠 [type] 区分，不用负数表示支出。 */
    val amountCents: Long,
    val categoryId: Long?,
    val accountId: Long?,
    /** 转账的目标账户，仅 [TxType.TRANSFER] 使用 */
    val toAccountId: Long? = null,
    /** 商家 / 交易对方。通知里能抓到就填，抓不到留空。 */
    val merchant: String? = null,
    val note: String? = null,
    val occurredAt: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val source: TxSource = TxSource.MANUAL,
    val dedupKey: String? = null,
)

/**
 * 预算。按月设，[categoryId] 为 null 表示总预算。
 * [month] 用 "yyyy-MM" 存，方便直接按字符串查一个月。
 * [isRecurring] 为 true 时，新的月份自动沿用上个月的额度。
 */
@Entity(
    tableName = "budget",
    indices = [Index(value = ["month", "categoryId"], unique = true)],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "yyyy-MM"；[isRecurring] 的模板行用 "*" */
    val month: String,
    val categoryId: Long?,
    /** 单位：分 */
    val amountCents: Long,
    val isRecurring: Boolean = false,
    /** 用掉这个比例时提醒，0.8 = 80% */
    val alertThreshold: Float = 0.8f,
)

/**
 * 储蓄目标。存钱罐模式：目标金额 + 已存入。
 * 存入/取出记在 [SavingsRecordEntity]，这里只存目标本身。
 */
@Entity(tableName = "savings_goal", indices = [Index("sortOrder")])
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 单位：分。0 表示不设上限，纯攒钱。 */
    val targetCents: Long,
    val icon: String = "Savings",
    val color: Int = 0xFF2E7D5B.toInt(),
    /** 目标日期，epoch millis，null 表示不限期 */
    val deadline: Long? = null,
    val note: String? = null,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** 储蓄的一次存入或取出。[amountCents] 正数存入，负数取出。 */
@Entity(
    tableName = "savings_record",
    indices = [Index("goalId"), Index("occurredAt")],
)
data class SavingsRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    /** 单位：分。正=存入，负=取出。 */
    val amountCents: Long,
    /** 从哪个账户划过来的，仅作记录 */
    val accountId: Long? = null,
    val note: String? = null,
    val occurredAt: Long = System.currentTimeMillis(),
)

/**
 * 通知解析规则。刻意存在库里而不是写死在代码里：
 * 微信改文案的时候，直接在设置页改正则就能修好，不用重新编译装包。
 *
 * [pattern] 是 Java 正则，用命名组取值，支持的组名：
 *   amount   金额（必须）
 *   merchant 商家
 * 例：^(?<merchant>.+?)向你付款(?<amount>[\d.]+)元$
 */
@Entity(tableName = "parse_rule", indices = [Index("packageName"), Index("priority")])
data class ParseRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 规则名，给用户看的 */
    val name: String,
    /** 目标应用包名，如 com.tencent.mm */
    val packageName: String,
    /** 匹配通知标题的正则，留空表示不限制标题 */
    val titlePattern: String? = null,
    /** 匹配通知正文并抽取金额的正则 */
    val pattern: String,
    /** 命中后记成什么类型 */
    val txType: TxType = TxType.EXPENSE,
    /** 默认账户，null 表示用应用的默认账户 */
    val accountId: Long? = null,
    /** 默认分类，null 表示留空等用户选 */
    val categoryId: Long? = null,
    /** 数字越小越先匹配 */
    val priority: Int = 100,
    val enabled: Boolean = true,
    val isSystem: Boolean = false,
)

/**
 * 捕获到的待确认记录。
 * 通知来了先落这张表，发一条"确认记账"通知，用户点一下才转成正式流水。
 * 不直接写 transactions，避免误判污染账本。
 */
@Entity(
    tableName = "capture",
    indices = [Index("status"), Index("capturedAt"), Index("fingerprint")],
)
data class CaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val title: String?,
    val text: String?,
    /** 解析出的金额，分 */
    val amountCents: Long,
    val merchant: String? = null,
    val txType: TxType = TxType.EXPENSE,
    /** 命中的规则 */
    val ruleId: Long? = null,
    /** 猜测的分类，来自商家学习 */
    val guessedCategoryId: Long? = null,
    val accountId: Long? = null,
    val status: CaptureStatus = CaptureStatus.PENDING,
    /** 通知自带的时间戳 */
    val postedAt: Long,
    val capturedAt: Long = System.currentTimeMillis(),
    /** 短时间内同一条通知重复回调的去重指纹 */
    val fingerprint: String,
    /** 确认后生成的流水 id */
    val transactionId: Long? = null,
)

/**
 * 商家 → 分类 的记忆。
 * 用户确认时选了什么分类就记下来，下次同一个商家直接预填。
 * [hitCount] 越高越可信。
 */
@Entity(tableName = "merchant_category", indices = [Index(value = ["merchant"], unique = true)])
data class MerchantCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchant: String,
    val categoryId: Long,
    val hitCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * 原始通知日志。给"捕获调试"页用。
 * 真机上先跑几天，看看微信到底发的什么文案，再据此调正则。
 * 只留最近若干条，定期清理。
 */
@Entity(tableName = "notification_log", indices = [Index("postedAt")])
data class NotificationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val title: String?,
    val text: String?,
    /** 通知的所有可读字段拼起来，方便排查漏抓 */
    val extrasDump: String? = null,
    /** 是否被某条规则命中 */
    val matched: Boolean = false,
    val matchedRuleId: Long? = null,
    val postedAt: Long,
    val loggedAt: Long = System.currentTimeMillis(),
)
