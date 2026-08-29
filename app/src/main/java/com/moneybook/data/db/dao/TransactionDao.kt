package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.moneybook.data.db.AccountAmount
import com.moneybook.data.db.CategoryAmount
import com.moneybook.data.db.DailyAmount
import com.moneybook.data.db.DedupCandidate
import com.moneybook.data.db.MerchantAmount
import com.moneybook.data.db.MonthlyAmount
import com.moneybook.data.db.PeriodSummary
import com.moneybook.data.db.TransactionDetail
import com.moneybook.data.model.TransactionEntity
import com.moneybook.data.model.TxType
import kotlinx.coroutines.flow.Flow

/**
 * 流水读写与统计。
 *
 * 几个贯穿全文件的约定：
 * - 时间区间一律 `occurredAt >= :start AND occurredAt < :end` 半开区间，和 [com.moneybook.data.util.DateUtil] 对齐。
 * - 分桶用 `date(occurredAt / 1000, 'unixepoch', 'localtime')`，让 SQLite 按设备时区切天，
 *   而不是按 UTC 切——按 UTC 切的话，晚上 8 点后的消费会算到第二天。
 * - 金额永远为正，支出/收入靠 `type` 过滤，所以 SUM 出来的数直接就是正的口径。
 * - 统计一律排除 TRANSFER：账户间转账不是收支，计进去会双倍虚增流水。
 */
@Dao
interface TransactionDao {

    // ---------------- 写 ----------------

    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Insert
    suspend fun insertAll(txs: List<TransactionEntity>): List<Long>

    @Update
    suspend fun update(tx: TransactionEntity)

    @Delete
    suspend fun delete(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    // ---------------- 单条读 ----------------

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun findById(id: Long): TransactionEntity?

    @Query("$DETAIL_SELECT WHERE t.id = :id")
    fun observeDetail(id: Long): Flow<TransactionDetail?>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    // ---------------- 列表 ----------------

    /** 某个时间区间的全部流水，新的在前。首页和明细页都用这个。 */
    @Query("$DETAIL_SELECT WHERE t.occurredAt >= :start AND t.occurredAt < :end ORDER BY t.occurredAt DESC, t.id DESC")
    fun observeRange(start: Long, end: Long): Flow<List<TransactionDetail>>

    /** 最近 n 条，不限时间。给首页"最近记录"和小组件用。 */
    @Query("$DETAIL_SELECT ORDER BY t.occurredAt DESC, t.id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionDetail>>

    /** 某分类在某区间的流水，从统计页点进来看明细 */
    @Query(
        """
        $DETAIL_SELECT
        WHERE t.occurredAt >= :start AND t.occurredAt < :end
          AND t.categoryId = :categoryId
        ORDER BY t.occurredAt DESC, t.id DESC
        """
    )
    fun observeByCategory(categoryId: Long, start: Long, end: Long): Flow<List<TransactionDetail>>

    /** 某账户在某区间的流水 */
    @Query(
        """
        $DETAIL_SELECT
        WHERE t.occurredAt >= :start AND t.occurredAt < :end
          AND (t.accountId = :accountId OR t.toAccountId = :accountId)
        ORDER BY t.occurredAt DESC, t.id DESC
        """
    )
    fun observeByAccount(accountId: Long, start: Long, end: Long): Flow<List<TransactionDetail>>

    /**
     * 搜索。商家、备注、分类名都能搜；纯数字的关键词额外按金额匹配。
     * [amountCents] 由调用方解析好传进来，解析不出来传 -1（金额不可能为负，等价于不参与匹配）。
     */
    @Query(
        """
        $DETAIL_SELECT
        WHERE (:keyword = ''
               OR t.merchant LIKE '%' || :keyword || '%'
               OR t.note LIKE '%' || :keyword || '%'
               OR c.name LIKE '%' || :keyword || '%'
               OR t.amountCents = :amountCents)
        ORDER BY t.occurredAt DESC, t.id DESC
        LIMIT :limit
        """
    )
    fun search(keyword: String, amountCents: Long, limit: Int = 200): Flow<List<TransactionDetail>>

    /** 导出用：一次性取全量，按时间正序，不用 Flow。 */
    @Query("$DETAIL_SELECT ORDER BY t.occurredAt ASC, t.id ASC")
    suspend fun loadAllForExport(): List<TransactionDetail>

    // ---------------- 汇总 ----------------

    /**
     * 一个区间的收支两个数。
     * 用 CASE 在一次扫描里同时算两个方向，比分别查两次快，也避免两次查询之间数据变化导致的不一致。
     * COALESCE 兜底：没有任何流水时 SUM 返回 NULL，不兜的话映射到非空 Long 会崩。
     */
    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amountCents ELSE 0 END), 0) AS expenseCents,
            COALESCE(SUM(CASE WHEN type = 'INCOME'  THEN amountCents ELSE 0 END), 0) AS incomeCents
        FROM transactions
        WHERE occurredAt >= :start AND occurredAt < :end
        """
    )
    fun observeSummary(start: Long, end: Long): Flow<PeriodSummary>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amountCents ELSE 0 END), 0) AS expenseCents,
            COALESCE(SUM(CASE WHEN type = 'INCOME'  THEN amountCents ELSE 0 END), 0) AS incomeCents
        FROM transactions
        WHERE occurredAt >= :start AND occurredAt < :end
        """
    )
    suspend fun getSummary(start: Long, end: Long): PeriodSummary

    /** 某类型在某区间的总额。预算校验用的就是这个。 */
    @Query(
        """
        SELECT COALESCE(SUM(amountCents), 0) FROM transactions
        WHERE type = :type AND occurredAt >= :start AND occurredAt < :end
        """
    )
    suspend fun getTotal(type: TxType, start: Long, end: Long): Long

    /** 某分类在某区间的总额。分类预算校验用。 */
    @Query(
        """
        SELECT COALESCE(SUM(amountCents), 0) FROM transactions
        WHERE type = :type AND categoryId = :categoryId
          AND occurredAt >= :start AND occurredAt < :end
        """
    )
    suspend fun getCategoryTotal(type: TxType, categoryId: Long, start: Long, end: Long): Long

    /** 按分类汇总，金额降序。饼图和分类排行。 */
    @Query(
        """
        SELECT t.categoryId AS categoryId,
               c.name       AS categoryName,
               c.icon       AS categoryIcon,
               c.color      AS categoryColor,
               SUM(t.amountCents) AS totalCents,
               COUNT(*)           AS txCount
        FROM transactions t
        LEFT JOIN category c ON c.id = t.categoryId
        WHERE t.type = :type AND t.occurredAt >= :start AND t.occurredAt < :end
        GROUP BY t.categoryId
        ORDER BY totalCents DESC
        """
    )
    fun observeByCategoryTotals(type: TxType, start: Long, end: Long): Flow<List<CategoryAmount>>

    /** 按账户汇总。"钱主要从微信出去的"这个结论从这里来。 */
    @Query(
        """
        SELECT t.accountId AS accountId,
               a.name      AS accountName,
               a.kind      AS accountKind,
               SUM(t.amountCents) AS totalCents,
               COUNT(*)           AS txCount
        FROM transactions t
        LEFT JOIN account a ON a.id = t.accountId
        WHERE t.type = :type AND t.occurredAt >= :start AND t.occurredAt < :end
        GROUP BY t.accountId
        ORDER BY totalCents DESC
        """
    )
    fun observeByAccountTotals(type: TxType, start: Long, end: Long): Flow<List<AccountAmount>>

    /** 按天汇总，用于月内日曲线。没有流水的那天不会出现在结果里，由界面补 0。 */
    @Query(
        """
        SELECT date(occurredAt / 1000, 'unixepoch', 'localtime') AS day,
               SUM(amountCents) AS totalCents
        FROM transactions
        WHERE type = :type AND occurredAt >= :start AND occurredAt < :end
        GROUP BY day
        ORDER BY day ASC
        """
    )
    fun observeDailyTotals(type: TxType, start: Long, end: Long): Flow<List<DailyAmount>>

    /** 按月汇总，用于多月趋势图。一次查完整段区间，界面按月份分桶。 */
    @Query(
        """
        SELECT strftime('%Y-%m', occurredAt / 1000, 'unixepoch', 'localtime') AS month,
               SUM(amountCents) AS totalCents
        FROM transactions
        WHERE type = :type AND occurredAt >= :start AND occurredAt < :end
        GROUP BY month
        ORDER BY month ASC
        """
    )
    fun observeMonthlyTotals(type: TxType, start: Long, end: Long): Flow<List<MonthlyAmount>>

    /** 商家排行。merchant 为空的不参与排行。 */
    @Query(
        """
        SELECT merchant AS merchant,
               SUM(amountCents) AS totalCents,
               COUNT(*)         AS txCount
        FROM transactions
        WHERE type = :type AND occurredAt >= :start AND occurredAt < :end
          AND merchant IS NOT NULL AND merchant != ''
        GROUP BY merchant
        ORDER BY totalCents DESC
        LIMIT :limit
        """
    )
    fun observeTopMerchants(type: TxType, start: Long, end: Long, limit: Int = 20): Flow<List<MerchantAmount>>

    /** 有流水的最早一天，用来限制统计页能往前翻到哪个月 */
    @Query("SELECT MIN(occurredAt) FROM transactions")
    suspend fun earliestOccurredAt(): Long?

    // ---------------- 对账去重 ----------------

    /** 强键判重：这个交易单号是否已经导入过 */
    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE dedupKey = :key)")
    suspend fun existsByDedupKey(key: String): Boolean

    @Query("SELECT dedupKey FROM transactions WHERE dedupKey IS NOT NULL")
    suspend fun loadAllDedupKeys(): List<String>

    /**
     * 天桶候选：同类型同金额、当天的流水。
     * CSV 导入时先用这个把候选缩到几行，再在内存里按 [com.moneybook.data.util.DedupKey.withinWindow] 做时间容差匹配。
     */
    @Query(
        """
        SELECT id, occurredAt, amountCents, type, merchant, dedupKey
        FROM transactions
        WHERE type = :type AND amountCents = :amountCents
          AND occurredAt >= :dayStart AND occurredAt < :dayEnd
        """
    )
    suspend fun findDedupCandidates(
        type: TxType,
        amountCents: Long,
        dayStart: Long,
        dayEnd: Long,
    ): List<DedupCandidate>

    /** 对账命中已有记录时，把交易单号补写回去，下次导入就能走强键判重 */
    @Query("UPDATE transactions SET dedupKey = :key WHERE id = :id")
    suspend fun setDedupKey(id: Long, key: String)

    /** 对账时用账单里更准确的商家名补全通知抓到的残缺商家名 */
    @Query("UPDATE transactions SET merchant = :merchant WHERE id = :id")
    suspend fun setMerchant(id: Long, merchant: String)

    /**
     * 批量导入。包在一个事务里，中途失败整批回滚，不会留下半截账。
     * 判重交给调用方（Repository）先做完，这里只负责落库。
     */
    @Transaction
    suspend fun importBatch(txs: List<TransactionEntity>): Int {
        if (txs.isEmpty()) return 0
        insertAll(txs)
        return txs.size
    }

    companion object {
        /**
         * 流水列表的公共 SELECT。分类、账户、转账目标账户都用 LEFT JOIN——
         * 分类可以为空（捕获后还没归类），账户也可以为空，用 INNER JOIN 会把这些行整个漏掉。
         */
        private const val DETAIL_SELECT = """
            SELECT t.*,
                   c.name  AS categoryName,
                   c.icon  AS categoryIcon,
                   c.color AS categoryColor,
                   a.name  AS accountName,
                   a.kind  AS accountKind,
                   ta.name AS toAccountName
            FROM transactions t
            LEFT JOIN category c  ON c.id  = t.categoryId
            LEFT JOIN account  a  ON a.id  = t.accountId
            LEFT JOIN account  ta ON ta.id = t.toAccountId
        """
    }
}
