package com.shopstock.pos.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class SyncStatus {
    PENDING, SYNCED, ERROR
}

/** How the customer paid. Stored as the enum name in the database. */
enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    MOBILE("Mobile money"),
    BANK("Bank");

    companion object {
        fun fromName(name: String): PaymentMethod =
            values().firstOrNull { it.name == name } ?: CASH
    }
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
    val sortOrder: Int = 0,
    val imagePath: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING.name,
    val isDeleted: Boolean = false
)

@Entity(tableName = "purchases", indices = [Index("itemId")])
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

/**
 * One row = one product line of a customer sale.
 * All lines sold together share the same [saleGroupId] (the "receipt").
 * Old rows from version 1 have an empty saleGroupId; use [groupKey] to group.
 */
@Entity(tableName = "sales", indices = [Index("itemId"), Index("saleGroupId")])
data class SaleEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val itemId: String,
    val dateIso: String,
    val piecesSold: Int,
    val soldPricePerPieceBirr: Double,
    val normalPriceSnapshotBirr: Double,
    val costPerPieceSnapshotBirr: Double,
    val soldBy: String = "Helper",
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING.name,
    val isDeleted: Boolean = false,
    val saleGroupId: String = "",
    val paymentMethod: String = PaymentMethod.CASH.name
) {
    val groupKey: String
        get() = saleGroupId.ifBlank { id }

    val totalRevenueBirr: Double
        get() = piecesSold * soldPricePerPieceBirr

    val grossProfitBirr: Double
        get() = (soldPricePerPieceBirr - costPerPieceSnapshotBirr) * piecesSold

    /** Money given away by selling below the normal price (never negative). */
    val discountBirr: Double
        get() = ((normalPriceSnapshotBirr - soldPricePerPieceBirr) * piecesSold).coerceAtLeast(0.0)
}

// Derived UI model combining live stock and weighted average cost
data class ItemWithStock(
    val item: ItemEntity,
    val currentStockPieces: Int,
    val weightedAvgCostBirr: Double
) {
    val isOut: Boolean
        get() = currentStockPieces <= 0

    val isLowStock: Boolean
        get() = currentStockPieces <= item.minStockLevel

    val isNegativeStock: Boolean
        get() = currentStockPieces < 0
}
