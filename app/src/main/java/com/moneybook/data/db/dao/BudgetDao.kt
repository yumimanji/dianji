package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.moneybook.data.db.BudgetProgress
import com.moneybook.data.model.BudgetEntity
import kotlinx.coroutines.flow.Flow

/**
 * 预算。
 *
 * 表里混了两种行，靠 [BudgetEntity.month] 区分：
 * - "yyyy-MM"：某个具体月份的预算，参与进度计算。
 * - "*"：循环预算模板，只是个额度记录，不参与任何进度计算。
 *   每月第一次打开应用时，用模板把当月的行补出来（见 Repository 的 ensureMonth）。
 *
 * 进度里的"已花"在 SQL 里用关联子查询算，不把整月流水拉到内存再求和：
 * 预算页每次可见都要刷新，拉全量在流水攒到几千条之后会明显卡。
 */
@Dao
interface BudgetDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(budgets: List<BudgetEntity>): List<Long>

    @Update
    suspend fun update(budget: BudgetEntity)

    @Query("DELETE FROM budget WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM budget WHERE month = :month")
    suspend fun deleteMonth(month: String)

    @Query("SELECT * FROM budget WHERE id = :id")
    suspend fun findById(id: Long): BudgetEntity?

    /** 某月某分类的预算行。[categoryId] 传 null 查总预算。 */
    @Query(
        """
        SELECT * FROM budget
        WHERE month = :month
          AND ((:categoryId IS NULL AND categoryId IS NULL) OR categoryId = :categoryId)
        LIMIT 1
        """
    )
    suspend fun find(month: String, categoryId: Long?): BudgetEntity?

    @Query("SELECT * FROM budget WHERE month = :month ORDER BY categoryId IS NOT NULL, categoryId")
    suspend fun getMonth(month: String): List<BudgetEntity>

    /** 循环预算模板 */
    @Query("SELECT * FROM budget WHERE month = '*' ORDER BY categoryId IS NOT NULL, categoryId")
    suspend fun getRecurringTemplates(): List<BudgetEntity>

    @Query("SELECT * FROM budget WHERE month = '*' ORDER BY categoryId IS NOT NULL, categoryId")
    fun observeRecurringTemplates(): Flow<List<BudgetEntity>>

    @Query("SELECT COUNT(*) FROM budget WHERE month = :month")
    suspend fun countMonth(month: String): Int

    /**
     * 某月的全部预算 + 已花金额，总预算排在最前。
     *
     * 子查询里的 `bg.categoryId IS NULL` 分支覆盖总预算：此时统计当月所有支出；
     * 否则只统计该分类的支出。两种情况都排除 TRANSFER —— 转账不是开销。
     */
    @Query(
        """
        SELECT bg.id            AS budgetId,
               bg.month         AS month,
               bg.categoryId    AS categoryId,
               c.name           AS categoryName,
               c.icon           AS categoryIcon,
               c.color          AS categoryColor,
               bg.amountCents   AS amountCents,
               bg.alertThreshold AS alertThreshold,
               COALESCE((
                   SELECT SUM(t.amountCents) FROM transactions t
                   WHERE t.type = 'EXPENSE'
                     AND t.occurredAt >= :start AND t.occurredAt < :end
                     AND (bg.categoryId IS NULL OR t.categoryId = bg.categoryId)
               ), 0)            AS spentCents
        FROM budget bg
        LEFT JOIN category c ON c.id = bg.categoryId
        WHERE bg.month = :month
        ORDER BY bg.categoryId IS NOT NULL, spentCents DESC
        """
    )
    fun observeProgress(month: String, start: Long, end: Long): Flow<List<BudgetProgress>>

    @Query(
        """
        SELECT bg.id            AS budgetId,
               bg.month         AS month,
               bg.categoryId    AS categoryId,
               c.name           AS categoryName,
               c.icon           AS categoryIcon,
               c.color          AS categoryColor,
               bg.amountCents   AS amountCents,
               bg.alertThreshold AS alertThreshold,
               COALESCE((
                   SELECT SUM(t.amountCents) FROM transactions t
                   WHERE t.type = 'EXPENSE'
                     AND t.occurredAt >= :start AND t.occurredAt < :end
                     AND (bg.categoryId IS NULL OR t.categoryId = bg.categoryId)
               ), 0)            AS spentCents
        FROM budget bg
        LEFT JOIN category c ON c.id = bg.categoryId
        WHERE bg.month = :month
        ORDER BY bg.categoryId IS NOT NULL, spentCents DESC
        """
    )
    suspend fun getProgress(month: String, start: Long, end: Long): List<BudgetProgress>

    /** 当月总预算的进度，首页那张卡只需要这一行 */
    @Query(
        """
        SELECT bg.id            AS budgetId,
               bg.month         AS month,
               bg.categoryId    AS categoryId,
               NULL             AS categoryName,
               NULL             AS categoryIcon,
               NULL             AS categoryColor,
               bg.amountCents   AS amountCents,
               bg.alertThreshold AS alertThreshold,
               COALESCE((
                   SELECT SUM(t.amountCents) FROM transactions t
                   WHERE t.type = 'EXPENSE'
                     AND t.occurredAt >= :start AND t.occurredAt < :end
               ), 0)            AS spentCents
        FROM budget bg
        WHERE bg.month = :month AND bg.categoryId IS NULL
        LIMIT 1
        """
    )
    fun observeTotalProgress(month: String, start: Long, end: Long): Flow<BudgetProgress?>
}
