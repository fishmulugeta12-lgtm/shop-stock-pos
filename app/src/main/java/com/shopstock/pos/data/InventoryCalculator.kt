package com.shopstock.pos.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object InventoryCalculator {

    private val eatTimeZone: TimeZone = TimeZone.getTimeZone("Africa/Addis_Ababa")

    private fun dayFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = eatTimeZone }

    fun nowIsoEat(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
        sdf.timeZone = eatTimeZone
        return sdf.format(Date())
    }

    fun todayDateEat(): String = dayFormat().format(Date())

    /** "2026-12-20" minus [days] days, as "yyyy-MM-dd". */
    fun dateMinusDays(dateYmd: String, days: Int): String {
        val fmt = dayFormat()
        val parsed = fmt.parse(dateYmd) ?: return dateYmd
        val cal = Calendar.getInstance(eatTimeZone, Locale.US)
        cal.time = parsed
        cal.add(Calendar.DAY_OF_MONTH, -days)
        return fmt.format(cal.time)
    }

    fun monthStart(dateYmd: String): String =
        if (dateYmd.length >= 8) dateYmd.take(8) + "01" else dateYmd

    fun formatReadableTimeEat(millis: Long): String {
        val sdf = SimpleDateFormat("MMM dd, HH:mm", Locale.US)
        sdf.timeZone = eatTimeZone
        return sdf.format(Date(millis))
    }

    /** Next free code like SKU-009, never re-using a code (even of removed products). */
    fun nextSku(existing: List<ItemEntity>): String {
        val highest = existing.mapNotNull {
            it.sku.removePrefix("SKU-").toIntOrNull()
        }.maxOrNull() ?: existing.size
        return "SKU-%03d".format(Locale.US, highest + 1)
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
