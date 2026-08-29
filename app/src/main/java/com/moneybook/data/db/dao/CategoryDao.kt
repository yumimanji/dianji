package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.moneybook.data.model.CategoryEntity
import com.moneybook.data.model.TxType
import kotlinx.coroutines.flow.Flow

/**
 * 分类。
 *
 * 删除策略：内置分类不允许删，自定义分类删除时也不物理删，只置 [CategoryEntity.archived]。
 * 物理删会让历史流水的 categoryId 变成悬空引用，统计页就出现一堆"未分类"，
 * 归档则保留历史账目的归类，只是新记账时不再出现在选择器里。
 */
@Dao
interface CategoryDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun findById(id: Long): CategoryEntity?

    /** 按名字找。商家学习和 CSV 导入要把账单里的分类名映射到本地分类。 */
    @Query("SELECT * FROM category WHERE name = :name AND type = :type LIMIT 1")
    suspend fun findByName(name: String, type: TxType): CategoryEntity?

    /** 某类型的可用分类，给记账页的选择器用 */
    @Query("SELECT * FROM category WHERE type = :type AND archived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeByType(type: TxType): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category WHERE type = :type AND archived = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getByType(type: TxType): List<CategoryEntity>

    /** 含归档的全部分类，给分类管理页用 */
    @Query("SELECT * FROM category ORDER BY type ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category ORDER BY type ASC, sortOrder ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("UPDATE category SET archived = :archived WHERE id = :id AND isSystem = 0")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE category SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: Long, sortOrder: Int)

    /** 真删。只允许删没有任何流水引用的自定义分类，调用方先查 [countTransactions]。 */
    @Query("DELETE FROM category WHERE id = :id AND isSystem = 0")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
    suspend fun countTransactions(categoryId: Long): Int

    @Query("SELECT COUNT(*) FROM category")
    suspend fun count(): Int

    /** 某类型里最大的排序值，新增分类时接在末尾 */
    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM category WHERE type = :type")
    suspend fun maxSortOrder(type: TxType): Int
}
