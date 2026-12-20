package com.shopstock.pos.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class SyncStatus {
    PENDING, SYNCED, ERROR
}

@Entity(tableName = "items")
data class ItemEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sku: String,
    val name: String,
    val piecesPerCarton: Int = 1,
    val normalSellPriceBirr: Double,
    val minStockLevel: Int = 5,
    val openingStockPieces: Int = 0,
    val openingCostPerPieceBirr: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING.name,
    val isDeleted: Boolean = false
)

@Entity(tableName = "purchases")
data class PurchaseEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val itemId: String,
    val dateIso: String,
    val cartonsBought: Int = 0,
    val loosePiecesBought: Int = 0,
    val piecesPerCartonSnapshot: Int = 1,
    val totalPaidBirr: Double,
    val supplierNote: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING.name,
    val isDeleted: Boolean = false
) {
    val totalPiecesAdded: Int
        get() = (cartonsBought * piecesPerCartonSnapshot) + loosePiecesBought
}

@Entity(tableName = "sales")
data class SaleEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val itemId: String,
    val dateIso: String,
    val piecesSold: Int,
    val soldPricePerPieceBirr: Double,
    val normalPriceSnapshotBirr: Double,
    val costPerPieceSnapshotBirr: Double,
    val soldBy: String = "Helper",
    val paymentMethod: String = "Cash",
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING.name,
    val isDeleted: Boolean = false
) {
    val totalRevenueBirr: Double
        get() = piecesSold * soldPricePerPieceBirr

    val grossProfitBirr: Double
        get() = (soldPricePerPieceBirr - costPerPieceSnapshotBirr) * piecesSold

    val isDiscounted: Boolean
        get() = soldPricePerPieceBirr < normalPriceSnapshotBirr - 0.01

    val discountTotalBirr: Double
        get() = ((normalPriceSnapshotBirr - soldPricePerPieceBirr) * piecesSold).coerceAtLeast(0.0)
}

// Derived UI model combining live stock and weighted average cost
data class ItemWithStock(
    val item: ItemEntity,
    val currentStockPieces: Int,
    val weightedAvgCostBirr: Double
) {
    val isLowStock: Boolean
        get() = currentStockPieces <= item.minStockLevel

    val isNegativeStock: Boolean
        get() = currentStockPieces < 0
}
