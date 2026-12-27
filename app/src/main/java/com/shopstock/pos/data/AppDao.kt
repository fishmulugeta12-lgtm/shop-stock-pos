package com.shopstock.pos.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    // --- ITEMS ---
    /** Every item including removed ones (so old sales can still show a product name). */
    @Query("SELECT * FROM items ORDER BY sortOrder ASC, name ASC")
    fun observeEveryItem(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items")
    suspend fun getEveryItem(): List<ItemEntity>

    @Query("SELECT COUNT(*) FROM items")
    suspend fun countItems(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: ItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<ItemEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSeedItems(items: List<ItemEntity>)

    @Query("UPDATE items SET isDeleted = 1, syncStatus = 'PENDING', updatedAt = :timestamp WHERE id = :itemId")
    suspend fun softDeleteItem(itemId: String, timestamp: Long)

    // --- PURCHASES ---
    @Query("SELECT * FROM purchases ORDER BY dateIso DESC")
    fun observeEveryPurchase(): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases")
    suspend fun getEveryPurchase(): List<PurchaseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPurchase(purchase: PurchaseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPurchases(purchases: List<PurchaseEntity>)

    @Query("UPDATE purchases SET isDeleted = 1, syncStatus = 'PENDING', updatedAt = :timestamp WHERE id = :purchaseId")
    suspend fun softDeletePurchase(purchaseId: String, timestamp: Long)

    // --- SALES ---
    @Query("SELECT * FROM sales ORDER BY dateIso DESC")
    fun observeEverySale(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales")
    suspend fun getEverySale(): List<SaleEntity>

    /** One call = one database transaction, so a sale is saved completely or not at all. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSales(sales: List<SaleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSale(sale: SaleEntity)

    /** Void a whole receipt (all lines of one customer sale). */
    @Query("UPDATE sales SET isDeleted = 1, syncStatus = 'PENDING', updatedAt = :timestamp WHERE saleGroupId = :groupId OR id = :groupId")
    suspend fun softDeleteSaleGroup(groupId: String, timestamp: Long)

    // --- SYNC QUEUE ---
    @Query("SELECT * FROM items WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingItems(): List<ItemEntity>

    @Query("SELECT * FROM purchases WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingPurchases(): List<PurchaseEntity>

    @Query("SELECT * FROM sales WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSales(): List<SaleEntity>

    // A record is only marked SYNCED if it was not changed again while the upload was running.
    @Query("UPDATE items SET syncStatus = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markItemSynced(id: String, updatedAt: Long)

    @Query("UPDATE purchases SET syncStatus = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markPurchaseSynced(id: String, updatedAt: Long)

    @Query("UPDATE sales SET syncStatus = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSaleSynced(id: String, updatedAt: Long)
}
