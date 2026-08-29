package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.moneybook.data.db.MonthlyAmount
import com.moneybook.data.db.SavingsProgress
import com.moneybook.data.model.SavingsGoalEntity
import com.moneybook.data.model.SavingsRecordEntity
import kotlinx.coroutines.flow.Flow

/**
 * 储蓄。目标 + 存取记录两张表一起管。
 *
 * 储蓄刻意不进 transactions 表：往存钱罐里放钱不是"开销"，
 * 混进去的话当月支出会被虚增，预算也会被无端吃掉。
 * 要看"这个月存了多少"，走 [observeMonthlySaved]。
 */
@Dao
interface SavingsDao {

    // ---------------- 目标 ----------------

    @Insert
    suspend fun insertGoal(goal: SavingsGoalEntity): Long

    @Insert
    suspend fun insertGoals(goals: List<SavingsGoalEntity>): List<Long>

    @Update
    suspend fun updateGoal(goal: SavingsGoalEntity)

    @Query("SELECT * FROM savings_goal WHERE id = :id")
    suspend fun findGoal(id: Long): SavingsGoalEntity?

    @Query("SELECT * FROM savings_goal WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActiveGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goal ORDER BY archived ASC, sortOrder ASC, id ASC")
    suspend fun getAllGoals(): List<SavingsGoalEntity>

    @Query("UPDATE savings_goal SET archived = :archived WHERE id = :id")
    suspend fun setGoalArchived(id: Long, archived: Boolean)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM savings_goal")
    suspend fun maxGoalSortOrder(): Int

    /** 删目标会连带删掉它的存取记录，由外键 CASCADE 保证，见 MoneyBookDatabase 的实体声明。 */
    @Query("DELETE FROM savings_goal WHERE id = :id")
    suspend fun deleteGoalById(id: Long)

    // ---------------- 存取记录 ----------------

    @Insert
    suspend fun insertRecord(record: SavingsRecordEntity): Long

    @Insert
    suspend fun insertRecords(records: List<SavingsRecordEntity>): List<Long>

    @Update
    suspend fun updateRecord(record: SavingsRecordEntity)

    @Delete
    suspend fun deleteRecord(record: SavingsRecordEntity)

    @Query("DELETE FROM savings_record WHERE id = :id")
    suspend fun deleteRecordById(id: Long)

    @Query("SELECT * FROM savings_record WHERE goalId = :goalId ORDER BY occurredAt DESC, id DESC")
    fun observeRecords(goalId: Long): Flow<List<SavingsRecordEntity>>

    @Query("SELECT * FROM savings_record ORDER BY occurredAt DESC, id DESC LIMIT :limit")
    fun observeRecentRecords(limit: Int): Flow<List<SavingsRecordEntity>>

    @Query("SELECT * FROM savings_record ORDER BY occurredAt ASC, id ASC")
    suspend fun getAllRecordsForExport(): List<SavingsRecordEntity>

    // ---------------- 汇总 ----------------

    /**
     * 目标 + 净存入。
     * SUM 直接把正负相加就是净额，取出记的是负数，不用额外的 CASE。
     */
    @Query(
        """
        SELECT g.id          AS goalId,
               g.name        AS name,
               g.targetCents AS targetCents,
               g.icon        AS icon,
               g.color       AS color,
               g.deadline    AS deadline,
               COALESCE(SUM(r.amountCents), 0) AS savedCents,
               COUNT(r.id)                     AS recordCount
        FROM savings_goal g
        LEFT JOIN savings_record r ON r.goalId = g.id
        WHERE g.archived = 0
        GROUP BY g.id
        ORDER BY g.sortOrder ASC, g.id ASC
        """
    )
    fun observeProgress(): Flow<List<SavingsProgress>>

    @Query(
        """
        SELECT g.id          AS goalId,
               g.name        AS name,
               g.targetCents AS targetCents,
               g.icon        AS icon,
               g.color       AS color,
               g.deadline    AS deadline,
               COALESCE(SUM(r.amountCents), 0) AS savedCents,
               COUNT(r.id)                     AS recordCount
        FROM savings_goal g
        LEFT JOIN savings_record r ON r.goalId = g.id
        WHERE g.id = :goalId
        GROUP BY g.id
        """
    )
    fun observeProgress(goalId: Long): Flow<SavingsProgress?>

    /** 所有未归档目标的存款总额，首页那张卡用 */
    @Query(
        """
        SELECT COALESCE(SUM(r.amountCents), 0)
        FROM savings_record r
        JOIN savings_goal g ON g.id = r.goalId
        WHERE g.archived = 0
        """
    )
    fun observeTotalSaved(): Flow<Long>

    /** 某区间的净存入，用于"这个月存了多少" */
    @Query(
        """
        SELECT COALESCE(SUM(amountCents), 0) FROM savings_record
        WHERE occurredAt >= :start AND occurredAt < :end
        """
    )
    fun observeSavedInRange(start: Long, end: Long): Flow<Long>

    /** 按月的净存入曲线 */
    @Query(
        """
        SELECT strftime('%Y-%m', occurredAt / 1000, 'unixepoch', 'localtime') AS month,
               SUM(amountCents) AS totalCents
        FROM savings_record
        WHERE occurredAt >= :start AND occurredAt < :end
        GROUP BY month
        ORDER BY month ASC
        """
    )
    fun observeMonthlySaved(start: Long, end: Long): Flow<List<MonthlyAmount>>
}
