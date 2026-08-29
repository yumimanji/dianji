package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.moneybook.data.model.CaptureEntity
import com.moneybook.data.model.CaptureStatus
import kotlinx.coroutines.flow.Flow

/**
 * 待确认的捕获记录。
 *
 * 通知解析出金额后先落这张表，再发一条"确认记账"通知；用户点确认才生成流水。
 * 中间隔这一层是因为正则一定会有误判 —— 直接写 transactions 的话，
 * 一条抓错的通知就会污染账本，而且用户往往过很久才发现。
 *
 * [existsFingerprint] 是防重复的关键：微信同一条通知会被 onNotificationPosted
 * 回调多次（内容更新、分组变化都触发），不挡的话一次消费会冒出好几条待确认。
 */
@Dao
interface CaptureDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(capture: CaptureEntity): Long

    @Update
    suspend fun update(capture: CaptureEntity)

    @Query("SELECT * FROM capture WHERE id = :id")
    suspend fun findById(id: Long): CaptureEntity?

    /** 同一指纹是否已经存在，无论什么状态。忽略过的也算存在，避免忽略后又冒出来。 */
    @Query("SELECT EXISTS(SELECT 1 FROM capture WHERE fingerprint = :fingerprint)")
    suspend fun existsFingerprint(fingerprint: String): Boolean

    /**
     * 指纹按分钟取整，跨分钟边界的重复回调会漏过 [existsFingerprint]。
     * 这里再补一道：同包名同金额、[windowStart] 之后是否已经抓到过。
     */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM capture
            WHERE packageName = :packageName
              AND amountCents = :amountCents
              AND capturedAt >= :windowStart
        )
        """
    )
    suspend fun existsSimilarRecently(packageName: String, amountCents: Long, windowStart: Long): Boolean

    @Query("SELECT * FROM capture WHERE status = :status ORDER BY capturedAt DESC, id DESC")
    fun observeByStatus(status: CaptureStatus = CaptureStatus.PENDING): Flow<List<CaptureEntity>>

    @Query("SELECT * FROM capture ORDER BY capturedAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<CaptureEntity>>

    @Query("SELECT * FROM capture WHERE status = 'PENDING' ORDER BY capturedAt ASC, id ASC")
    suspend fun getPending(): List<CaptureEntity>

    @Query("SELECT COUNT(*) FROM capture WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM capture WHERE status = 'PENDING'")
    suspend fun pendingCount(): Int

    /** 确认后回填生成的流水 id，并把状态推到 CONFIRMED */
    @Query(
        """
        UPDATE capture
        SET status = 'CONFIRMED', transactionId = :transactionId, guessedCategoryId = :categoryId
        WHERE id = :id
        """
    )
    suspend fun markConfirmed(id: Long, transactionId: Long, categoryId: Long?)

    @Query("UPDATE capture SET status = 'IGNORED' WHERE id = :id")
    suspend fun markIgnored(id: Long)

    @Query("UPDATE capture SET status = 'IGNORED' WHERE status = 'PENDING'")
    suspend fun ignoreAllPending(): Int

    @Query("DELETE FROM capture WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * 清理已处理的旧记录。待确认的不删 —— 用户可能就是攒着周末一起归类的。
     */
    @Query("DELETE FROM capture WHERE status != 'PENDING' AND capturedAt < :before")
    suspend fun pruneProcessedBefore(before: Long): Int
}
