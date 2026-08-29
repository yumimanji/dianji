package com.moneybook.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.moneybook.data.model.AccountKind
import com.moneybook.data.model.TransactionEntity
import com.moneybook.data.model.TxType

/**
 * 查询结果的投影类。刻意不用 @Relation 做一对多嵌套：
 * 流水列表要显示分类名和账户名，用 JOIN 一次查出扁平结构，
 * 比 @Relation 的两段式查询在长列表上更省事，也不会 N+1。
 */

/** 流水列表的一行：流水本体 + 分类/账户的展示字段 */
data class TransactionDetail(
    @Embedded val tx: TransactionEntity,
    @ColumnInfo(name = "categoryName") val categoryName: String?,
    @ColumnInfo(name = "categoryIcon") val categoryIcon: String?,
    @ColumnInfo(name = "categoryColor") val categoryColor: Int?,
    @ColumnInfo(name = "accountName") val accountName: String?,
    @ColumnInfo(name = "accountKind") val accountKind: AccountKind?,
    @ColumnInfo(name = "toAccountName") val toAccountName: String?,
)

/** 按分类汇总，用于饼图和分类排行 */
data class CategoryAmount(
    @ColumnInfo(name = "categoryId") val categoryId: Long?,
    @ColumnInfo(name = "categoryName") val categoryName: String?,
    @ColumnInfo(name = "categoryIcon") val categoryIcon: String?,
    @ColumnInfo(name = "categoryColor") val categoryColor: Int?,
    @ColumnInfo(name = "totalCents") val totalCents: Long,
    @ColumnInfo(name = "txCount") val txCount: Int,
)

/** 按账户汇总，用于"钱从哪个渠道出去的"分析 */
data class AccountAmount(
    @ColumnInfo(name = "accountId") val accountId: Long?,
    @ColumnInfo(name = "accountName") val accountName: String?,
    @ColumnInfo(name = "accountKind") val accountKind: AccountKind?,
    @ColumnInfo(name = "totalCents") val totalCents: Long,
    @ColumnInfo(name = "txCount") val txCount: Int,
)

/** 按天汇总。[day] 是 "yyyy-MM-dd"，由 SQLite 的 date() 按本地时区算出来。 */
data class DailyAmount(
    @ColumnInfo(name = "day") val day: String,
    @ColumnInfo(name = "totalCents") val totalCents: Long,
)

/** 按月汇总。[month] 是 "yyyy-MM"。 */
data class MonthlyAmount(
    @ColumnInfo(name = "month") val month: String,
    @ColumnInfo(name = "totalCents") val totalCents: Long,
)

/** 一个月的收入/支出两个数一起取回来，省一次查询 */
data class PeriodSummary(
    @ColumnInfo(name = "expenseCents") val expenseCents: Long,
    @ColumnInfo(name = "incomeCents") val incomeCents: Long,
) {
    /** 结余 = 收入 - 支出，可以为负 */
    val netCents: Long get() = incomeCents - expenseCents
}

/** 商家排行，用于"最常在哪花钱" */
data class MerchantAmount(
    @ColumnInfo(name = "merchant") val merchant: String,
    @ColumnInfo(name = "totalCents") val totalCents: Long,
    @ColumnInfo(name = "txCount") val txCount: Int,
)

/**
 * 预算 + 当月已花。
 * 已花金额在 SQL 里算好，避免把整月流水拉到内存再求和。
 */
data class BudgetProgress(
    @ColumnInfo(name = "budgetId") val budgetId: Long,
    @ColumnInfo(name = "month") val month: String,
    @ColumnInfo(name = "categoryId") val categoryId: Long?,
    @ColumnInfo(name = "categoryName") val categoryName: String?,
    @ColumnInfo(name = "categoryIcon") val categoryIcon: String?,
    @ColumnInfo(name = "categoryColor") val categoryColor: Int?,
    @ColumnInfo(name = "amountCents") val amountCents: Long,
    @ColumnInfo(name = "alertThreshold") val alertThreshold: Float,
    @ColumnInfo(name = "spentCents") val spentCents: Long,
) {
    val isTotal: Boolean get() = categoryId == null
    val remainingCents: Long get() = amountCents - spentCents
    val progress: Float get() = if (amountCents <= 0) 0f else (spentCents.toDouble() / amountCents).toFloat()
    val exceeded: Boolean get() = spentCents > amountCents
    val shouldAlert: Boolean get() = amountCents > 0 && progress >= alertThreshold
}

/** 储蓄目标 + 已存入净额 */
data class SavingsProgress(
    @ColumnInfo(name = "goalId") val goalId: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "targetCents") val targetCents: Long,
    @ColumnInfo(name = "icon") val icon: String,
    @ColumnInfo(name = "color") val color: Int,
    @ColumnInfo(name = "deadline") val deadline: Long?,
    /** 存入减取出的净额，可能为 0 */
    @ColumnInfo(name = "savedCents") val savedCents: Long,
    @ColumnInfo(name = "recordCount") val recordCount: Int,
) {
    val hasTarget: Boolean get() = targetCents > 0
    val remainingCents: Long get() = (targetCents - savedCents).coerceAtLeast(0)
    val progress: Float get() = if (targetCents <= 0) 0f else (savedCents.toDouble() / targetCents).toFloat().coerceIn(0f, 1f)
    val reached: Boolean get() = hasTarget && savedCents >= targetCents
}

/** 对账候选：为了在内存里做时间容差匹配，只取必要的几列 */
data class DedupCandidate(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "occurredAt") val occurredAt: Long,
    @ColumnInfo(name = "amountCents") val amountCents: Long,
    @ColumnInfo(name = "type") val type: TxType,
    @ColumnInfo(name = "merchant") val merchant: String?,
    @ColumnInfo(name = "dedupKey") val dedupKey: String?,
)
