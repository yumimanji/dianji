package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.moneybook.data.model.ParseRuleEntity
import kotlinx.coroutines.flow.Flow

/**
 * 通知解析规则。
 *
 * 规则存在库里而不是写死在代码里，是为了微信改文案的时候能在设置页直接改正则，
 * 不用重新编译装包。所以这里读得比写得多，而且读的路径要够快：
 * 每条通知来都要查一遍规则表，[getEnabledFor] 走 packageName 索引 + priority 排序。
 */
@Dao
interface ParseRuleDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(rule: ParseRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(rules: List<ParseRuleEntity>): List<Long>

    @Update
    suspend fun update(rule: ParseRuleEntity)

    @Query("DELETE FROM parse_rule WHERE id = :id AND isSystem = 0")
    suspend fun deleteUserRuleById(id: Long): Int

    @Query("SELECT * FROM parse_rule WHERE id = :id")
    suspend fun findById(id: Long): ParseRuleEntity?

    /**
     * 某个应用启用中的规则，priority 小的在前。
     * 通知捕获的热路径，每条通知调一次。
     */
    @Query(
        """
        SELECT * FROM parse_rule
        WHERE packageName = :packageName AND enabled = 1
        ORDER BY priority ASC, id ASC
        """
    )
    suspend fun getEnabledFor(packageName: String): List<ParseRuleEntity>

    /** 所有启用中的规则涉及的包名，用来在收到通知时先做一次廉价过滤 */
    @Query("SELECT DISTINCT packageName FROM parse_rule WHERE enabled = 1")
    suspend fun getWatchedPackages(): List<String>

    @Query("SELECT DISTINCT packageName FROM parse_rule WHERE enabled = 1")
    fun observeWatchedPackages(): Flow<List<String>>

    @Query("SELECT * FROM parse_rule ORDER BY packageName ASC, priority ASC, id ASC")
    fun observeAll(): Flow<List<ParseRuleEntity>>

    @Query("SELECT * FROM parse_rule ORDER BY packageName ASC, priority ASC, id ASC")
    suspend fun getAll(): List<ParseRuleEntity>

    @Query("UPDATE parse_rule SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("SELECT COUNT(*) FROM parse_rule")
    suspend fun count(): Int

    /** 恢复内置规则：先清掉内置的，再由 Seed 重新插一遍 */
    @Query("DELETE FROM parse_rule WHERE isSystem = 1")
    suspend fun deleteSystemRules()
}
