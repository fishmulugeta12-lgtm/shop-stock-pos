package com.shopstock.pos.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object InventoryCalculator {

    private val eatTimeZone: TimeZone = TimeZone.getTimeZone("Africa/Addis_Ababa")

    fun nowIsoEat(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
        sdf.timeZone = eatTimeZone
        return sdf.format(Date())
    }

    fun todayDateEat(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = eatTimeZone
        return sdf.format(Date())
    }

    fun formatReadableTimeEat(millis: Long): String {
        val sdf = SimpleDateFormat("MMM dd, HH:mm", Locale.US)
        sdf.timeZone = eatTimeZone
        return sdf.format(Date(millis))
    }

    fun computeItemsWithStock(
        items: List<ItemEntity>,
        purchases: List<PurchaseEntity>,
        sales: List<SaleEntity>
    ): List<ItemWithStock> {
        val purchasesByItem = purchases.filter { !it.isDeleted }.groupBy { it.itemId }
        val salesByItem = sales.filter { !it.isDeleted }.groupBy { it.itemId }

        return items.filter { !it.isDeleted }.map { item ->
            val itemPurchases = purchasesByItem[item.id].orEmpty()
            val itemSales = salesByItem[item.id].orEmpty()

            val totalPurchasedPieces = itemPurchases.sumOf { it.totalPiecesAdded }
            val totalPurchasedCost = itemPurchases.sumOf { it.totalPaidBirr }
            val totalSoldPieces = itemSales.sumOf { it.piecesSold }

            val currentStock = item.openingStockPieces + totalPurchasedPieces - totalSoldPieces

            val totalAvailablePieces = item.openingStockPieces + totalPurchasedPieces
            val totalAvailableCost = (item.openingStockPieces * item.openingCostPerPieceBirr) + totalPurchasedCost

            val weightedAvgCost = if (totalAvailablePieces > 0) {
                totalAvailableCost / totalAvailablePieces
            } else {
                item.openingCostPerPieceBirr
            }

            ItemWithStock(
                item = item,
                currentStockPieces = currentStock,
                weightedAvgCostBirr = weightedAvgCost
            )
        }
    }
}
