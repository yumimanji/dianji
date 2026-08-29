package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.moneybook.data.model.NotificationLogEntity
import kotlinx.coroutines.flow.Flow

/**
 * 原始通知日志，给"捕获调试"页用。
 *
 * 微信支付通知的确切文案没法凭空猜，必须真机上跑几天看它到底发的什么。
 * 这张表把每条通知的原文都留下来，包括没被规则命中的 —— 漏抓的样本恰恰是最有用的，
 * 拿它去调正则比盲写规则靠谱得多。
 *
 * 日志会一直涨，所以留了 [pruneKeepLatest]，定期只保留最近若干条。
 */
@Dao
interface NotificationLogDao {

    @Insert
    suspend fun insert(log: NotificationLogEntity): Long

    @Query("SELECT * FROM notification_log ORDER BY postedAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<NotificationLogEntity>>

    /** 只看没被命中的，调正则时最常用的视图 */
    @Query("SELECT * FROM notification_log WHERE matched = 0 ORDER BY postedAt DESC, id DESC LIMIT :limit")
    fun observeUnmatched(limit: Int = 200): Flow<List<NotificationLogEntity>>

    @Query("SELECT * FROM notification_log WHERE packageName = :packageName ORDER BY postedAt DESC, id DESC LIMIT :limit")
    fun observeByPackage(packageName: String, limit: Int = 200): Flow<List<NotificationLogEntity>>

    /** 导出日志给我看的时候用，按时间正序读全量 */
    @Query("SELECT * FROM notification_log ORDER BY postedAt ASC, id ASC")
    suspend fun getAllForExport(): List<NotificationLogEntity>

    @Query("SELECT COUNT(*) FROM notification_log")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notification_log WHERE matched = 1")
    fun observeMatchedCount(): Flow<Int>

    /**
     * 只保留最近 [keep] 条。
     * 用子查询取第 keep 条的 id 当水位线，比先查全部 id 再 IN 删要省内存。
     */
    @Query(
        """
        DELETE FROM notification_log
        WHERE id NOT IN (
            SELECT id FROM notification_log ORDER BY id DESC LIMIT :keep
        )
        """
    )
    suspend fun pruneKeepLatest(keep: Int): Int

    @Query("DELETE FROM notification_log")
    suspend fun deleteAll()
}
