package com.shopstock.pos.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    // --- ITEMS ---
    @Query("SELECT * FROM items WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeAllItems(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllItemsOnce(): List<ItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: ItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSeedItems(items: List<ItemEntity>)

    // --- PURCHASES ---
    @Query("SELECT * FROM purchases WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeAllPurchases(): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases WHERE isDeleted = 0")
    suspend fun getAllPurchasesOnce(): List<PurchaseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPurchase(purchase: PurchaseEntity)

    // --- SALES ---
    @Query("SELECT * FROM sales WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeAllSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    suspend fun getAllSalesOnce(): List<SaleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSale(sale: SaleEntity)

    @Query("UPDATE sales SET isDeleted = 1, syncStatus = 'PENDING', updatedAt = :timestamp WHERE id = :saleId")
    suspend fun softDeleteSale(saleId: String, timestamp: Long = System.currentTimeMillis())

    // --- SYNC QUEUE QUERIES ---
    @Query("SELECT * FROM items WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingItems(): List<ItemEntity>

    @Query("SELECT * FROM purchases WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingPurchases(): List<PurchaseEntity>

    @Query("SELECT * FROM sales WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSales(): List<SaleEntity>

    @Query("UPDATE items SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun updateItemsSyncStatus(ids: List<String>, status: String)

    @Query("UPDATE purchases SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun updatePurchasesSyncStatus(ids: List<String>, status: String)

    @Query("UPDATE sales SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun updateSalesSyncStatus(ids: List<String>, status: String)
}
