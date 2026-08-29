package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.moneybook.data.model.AccountEntity
import com.moneybook.data.model.AccountKind
import kotlinx.coroutines.flow.Flow

/**
 * 账户。和分类一样，删除走归档而不是物理删。
 *
 * [AccountEntity.balance] 不由这里自动维护：本地自用不做强对账，
 * 每笔流水都去改余额只会在漏记一笔之后越差越远，反而更误导。
 * 需要看渠道花了多少，走 [TransactionDao.observeByAccountTotals]。
 */
@Dao
interface AccountDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(accounts: List<AccountEntity>): List<Long>

    @Update
    suspend fun update(account: AccountEntity)

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun findById(id: Long): AccountEntity?

    /** 按渠道找。通知捕获时要把"微信"这个包名映射到微信账户。 */
    @Query("SELECT * FROM account WHERE kind = :kind AND archived = 0 ORDER BY sortOrder ASC, id ASC LIMIT 1")
    suspend fun findByKind(kind: AccountKind): AccountEntity?

    @Query("SELECT * FROM account WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): AccountEntity?

    @Query("SELECT * FROM account WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM account WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getActive(): List<AccountEntity>

    @Query("SELECT * FROM account ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM account ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<AccountEntity>

    @Query("UPDATE account SET archived = :archived WHERE id = :id AND isSystem = 0")
    suspend fun setArchived(id: Long, archived: Boolean)

    /** 手动校准余额。用户自己在设置页对一次账，比程序猜要准。 */
    @Query("UPDATE account SET balance = :balanceCents WHERE id = :id")
    suspend fun setBalance(id: Long, balanceCents: Long)

    @Query("UPDATE account SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: Long, sortOrder: Int)

    @Query("DELETE FROM account WHERE id = :id AND isSystem = 0")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun countTransactions(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM account")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM account")
    suspend fun maxSortOrder(): Int
}
