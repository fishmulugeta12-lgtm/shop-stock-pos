package com.shopstock.pos.data

/**
 * Starter product list for the shop. Inserted once on first launch.
 * updatedAt = 1 on purpose: if the shop restores from a backup, the backup's
 * (newer) version of each product always wins over these starter values.
 */
object SeedData {
    val starterItems: List<ItemEntity> = listOf(
        ItemEntity(id = "sku-sinu-plug", sku = "SKU-001", name = "Sinu Plug", piecesPerCarton = 12, normalSellPriceBirr = 180.0, minStockLevel = 10, openingStockPieces = 48, openingCostPerPieceBirr = 138.0, updatedAt = 1L),
        ItemEntity(id = "sku-led-bt", sku = "SKU-002", name = "LED Bluetooth Ceiling Light", piecesPerCarton = 6, normalSellPriceBirr = 6000.0, minStockLevel = 3, openingStockPieces = 2, openingCostPerPieceBirr = 4800.0, updatedAt = 1L),
        ItemEntity(id = "sku-led-400", sku = "SKU-003", name = "LED 400 Size Panel", piecesPerCarton = 10, normalSellPriceBirr = 5000.0, minStockLevel = 4, openingStockPieces = 3, openingCostPerPieceBirr = 3900.0, updatedAt = 1L),
        ItemEntity(id = "sku-20w", sku = "SKU-004", name = "20W Panel Light", piecesPerCarton = 20, normalSellPriceBirr = 450.0, minStockLevel = 8, openingStockPieces = 5, openingCostPerPieceBirr = 310.0, updatedAt = 1L),
        ItemEntity(id = "sku-chint-32", sku = "SKU-005", name = "Chint 32A Breaker", piecesPerCarton = 12, normalSellPriceBirr = 380.0, minStockLevel = 6, openingStockPieces = 4, openingCostPerPieceBirr = 260.0, updatedAt = 1L),
        ItemEntity(id = "sku-spot", sku = "SKU-006", name = "Spot Light", piecesPerCarton = 24, normalSellPriceBirr = 220.0, minStockLevel = 10, openingStockPieces = 6, openingCostPerPieceBirr = 150.0, updatedAt = 1L),
        ItemEntity(id = "sku-star-triple", sku = "SKU-007", name = "Star Triple Socket", piecesPerCarton = 15, normalSellPriceBirr = 320.0, minStockLevel = 6, openingStockPieces = 4, openingCostPerPieceBirr = 220.0, updatedAt = 1L),
        ItemEntity(id = "sku-songru-plug", sku = "SKU-008", name = "Songru Plug", piecesPerCarton = 20, normalSellPriceBirr = 150.0, minStockLevel = 10, openingStockPieces = 0, openingCostPerPieceBirr = 105.0, updatedAt = 1L)
    )
}
