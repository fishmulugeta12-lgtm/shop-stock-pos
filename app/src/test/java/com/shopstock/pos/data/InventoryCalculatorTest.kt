package com.shopstock.pos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryCalculatorTest {

    private fun item(id: String = "a", opening: Int = 10, cost: Double = 100.0, min: Int = 5) = ItemEntity(
        id = id, sku = "SKU-001", name = "Test", piecesPerCarton = 12,
        normalSellPriceBirr = 150.0, minStockLevel = min,
        openingStockPieces = opening, openingCostPerPieceBirr = cost
    )

    private fun purchase(itemId: String = "a", cartons: Int = 0, loose: Int = 0, paid: Double, deleted: Boolean = false) =
        PurchaseEntity(
            itemId = itemId, dateIso = "2026-12-01T10:00:00+03:00",
            cartonsBought = cartons, loosePiecesBought = loose, piecesPerCartonSnapshot = 12,
            totalPaidBirr = paid, isDeleted = deleted
        )

    private fun sale(itemId: String = "a", qty: Int, price: Double = 150.0, cost: Double = 100.0, deleted: Boolean = false) =
        SaleEntity(
            itemId = itemId, dateIso = "2026-12-02T10:00:00+03:00", piecesSold = qty,
            soldPricePerPieceBirr = price, normalPriceSnapshotBirr = 150.0,
            costPerPieceSnapshotBirr = cost, isDeleted = deleted
        )

    @Test
    fun stockIsOpeningPlusPurchasesMinusSales() {
        val result = InventoryCalculator.computeItemsWithStock(
            listOf(item()),
            listOf(purchase(cartons = 2, loose = 3, paid = 3000.0)), // 2*12 + 3 = 27
            listOf(sale(qty = 5))
        ).single()
        assertEquals(10 + 27 - 5, result.currentStockPieces)
    }

    @Test
    fun weightedAverageCostMixesOpeningStockAndPurchases() {
        val result = InventoryCalculator.computeItemsWithStock(
            listOf(item(opening = 10, cost = 100.0)),
            listOf(purchase(loose = 20, paid = 3000.0)),
            emptyList()
        ).single()
        assertEquals(4000.0 / 30.0, result.weightedAvgCostBirr, 0.0001)
    }

    @Test
    fun removedPurchasesAndSalesAreIgnored() {
        val result = InventoryCalculator.computeItemsWithStock(
            listOf(item()),
            listOf(purchase(loose = 50, paid = 9999.0, deleted = true)),
            listOf(sale(qty = 4, deleted = true))
        ).single()
        assertEquals(10, result.currentStockPieces)
        assertEquals(100.0, result.weightedAvgCostBirr, 0.0001)
    }

    @Test
    fun overSellingGivesNegativeStockAndOutLevel() {
        val result = InventoryCalculator.computeItemsWithStock(
            listOf(item(opening = 2)), emptyList(), listOf(sale(qty = 5))
        ).single()
        assertEquals(-3, result.currentStockPieces)
        assertTrue(result.isNegativeStock)
        assertTrue(result.isOut)
    }

    @Test
    fun lowStockUsesMinimumLevel() {
        val low = InventoryCalculator.computeItemsWithStock(listOf(item(opening = 5, min = 5)), emptyList(), emptyList()).single()
        val ok = InventoryCalculator.computeItemsWithStock(listOf(item(opening = 6, min = 5)), emptyList(), emptyList()).single()
        assertTrue(low.isLowStock)
        assertFalse(ok.isLowStock)
    }

    @Test
    fun removedItemsAreNotListed() {
        val removed = item(id = "gone").copy(isDeleted = true)
        val result = InventoryCalculator.computeItemsWithStock(listOf(item(), removed), emptyList(), emptyList())
        assertEquals(listOf("a"), result.map { it.item.id })
    }

    @Test
    fun saleProfitDiscountAndReceiptKey() {
        val s = sale(qty = 3, price = 140.0, cost = 100.0)
        assertEquals(420.0, s.totalRevenueBirr, 0.0001)
        assertEquals(120.0, s.grossProfitBirr, 0.0001)
        assertEquals(30.0, s.discountBirr, 0.0001)
        assertEquals(s.id, s.groupKey) // old sales without a receipt id group by themselves
        assertEquals("g1", s.copy(saleGroupId = "g1").groupKey)
        assertEquals(0.0, sale(qty = 2, price = 200.0).discountBirr, 0.0001) // selling above normal is not a discount
    }

    @Test
    fun nextSkuNeverReusesACode() {
        val items = listOf(item().copy(sku = "SKU-007"), item(id = "b").copy(sku = "SKU-003", isDeleted = true))
        assertEquals("SKU-008", InventoryCalculator.nextSku(items))
    }

    @Test
    fun dateHelpers() {
        assertEquals("2026-02-28", InventoryCalculator.dateMinusDays("2026-03-01", 1))
        assertEquals("2026-12-14", InventoryCalculator.dateMinusDays("2026-12-20", 6))
        assertEquals("2026-12-01", InventoryCalculator.monthStart("2026-12-20"))
    }

    @Test
    fun unknownPaymentMethodFallsBackToCash() {
        assertEquals(PaymentMethod.CASH, PaymentMethod.fromName("???"))
        assertEquals(PaymentMethod.MOBILE, PaymentMethod.fromName("MOBILE"))
    }
}
