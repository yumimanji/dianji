package com.moneybook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.moneybook.data.model.MerchantCategoryEntity

/**
 * 商家 → 分类 的记忆。
 *
 * 用户确认捕获时选了什么分类就记下来，下次同一个商家直接预填。
 * 这是"确认记账"这个交互能越用越省事的原因：头几次要选分类，之后基本一点就完事。
 *
 * 匹配上刻意做得宽松（[findByMerchantLike]）：通知里的商家名经常被截断，
 * "瑞幸咖啡(西湖店)" 和 "瑞幸咖啡" 应该认成同一个。
 */
@Dao
interface MerchantCategoryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MerchantCategoryEntity): Long

    @Query("SELECT * FROM merchant_category WHERE merchant = :merchant")
    suspend fun findByMerchant(merchant: String): MerchantCategoryEntity?

    /**
     * 前缀模糊匹配，命中多条时取 hitCount 最高的那条。
     * 传进来的商家名可能比库里存的长，也可能更短，所以两个方向都比一次。
     */
    @Query(
        """
        SELECT * FROM merchant_category
        WHERE :merchant LIKE merchant || '%' OR merchant LIKE :merchant || '%'
        ORDER BY hitCount DESC, updatedAt DESC
        LIMIT 1
        """
    )
    suspend fun findByMerchantLike(merchant: String): MerchantCategoryEntity?

    @Query("UPDATE merchant_category SET hitCount = hitCount + 1, updatedAt = :now WHERE id = :id")
    suspend fun bumpHit(id: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE merchant_category SET categoryId = :categoryId, hitCount = hitCount + 1, updatedAt = :now WHERE id = :id")
    suspend fun relearn(id: Long, categoryId: Long, now: Long = System.currentTimeMillis())

    /**
     * 学一次。已经有记录且分类没变就只加计数；分类变了就跟着改 ——
     * 用户改了分类说明上次学错了，以最近一次的选择为准。
     */
    @Transaction
    suspend fun learn(merchant: String, categoryId: Long) {
        val name = merchant.trim()
        if (name.isEmpty()) return
        val existing = findByMerchant(name)
        when {
            existing == null -> upsert(MerchantCategoryEntity(merchant = name, categoryId = categoryId))
            existing.categoryId == categoryId -> bumpHit(existing.id)
            else -> relearn(existing.id, categoryId)
        }
    }

    /** 猜分类：先精确匹配，再退到模糊匹配 */
    @Transaction
    suspend fun guessCategoryId(merchant: String?): Long? {
        val name = merchant?.trim().orEmpty()
        if (name.isEmpty()) return null
        return (findByMerchant(name) ?: findByMerchantLike(name))?.categoryId
    }

    @Query("SELECT * FROM merchant_category ORDER BY hitCount DESC, updatedAt DESC")
    suspend fun getAll(): List<MerchantCategoryEntity>

    @Query("DELETE FROM merchant_category WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** 分类被删除时，把指向它的记忆一起清掉，免得预填到一个不存在的分类 */
    @Query("DELETE FROM merchant_category WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)

    @Query("DELETE FROM merchant_category")
    suspend fun deleteAll()
}
