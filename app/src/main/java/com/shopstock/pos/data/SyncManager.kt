package com.shopstock.pos.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class SyncResult {
    data class Success(val syncedCount: Int, val message: String) : SyncResult()
    data class Failure(val error: String) : SyncResult()
}

class SyncManager(
    private val dao: AppDao,
    private val prefs: PreferencesManager
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun syncPendingRecords(): SyncResult = withContext(Dispatchers.IO) {
        val url = prefs.getWebAppUrl()
        if (url.isBlank() || !url.startsWith("https://")) {
            return@withContext SyncResult.Failure("Set a valid Google Apps Script HTTPS URL in Sync settings first.")
        }

        val allItems = dao.getAllItemsOnce()
        val itemNamesById = allItems.associate { it.id to it.name }

        val pendingItems = dao.getPendingItems()
        val pendingPurchases = dao.getPendingPurchases()
        val pendingSales = dao.getPendingSales()

        val totalCount = pendingItems.size + pendingPurchases.size + pendingSales.size
        if (totalCount == 0) {
            return@withContext SyncResult.Success(0, "All records are already synced.")
        }

        try {
            val payload = JSONObject().apply {
                put("timezone", "Africa/Addis_Ababa")
                put("sentAt", InventoryCalculator.nowIsoEat())

                put("items", JSONArray().apply {
                    pendingItems.forEach { item ->
                        put(JSONObject().apply {
                            put("id", item.id)
                            put("sku", item.sku)
                            put("name", item.name)
                            put("piecesPerCarton", item.piecesPerCarton)
                            put("normalSellPriceBirr", item.normalSellPriceBirr)
                            put("minStockLevel", item.minStockLevel)
                            put("openingStockPieces", item.openingStockPieces)
                            put("openingCostPerPieceBirr", item.openingCostPerPieceBirr)
                            put("updatedAt", item.updatedAt)
                            put("isDeleted", item.isDeleted)
                        })
                    }
                })

                put("purchases", JSONArray().apply {
                    pendingPurchases.forEach { p ->
                        val itemName = itemNamesById[p.itemId] ?: p.itemId
                        val cartonEquiv = if (p.piecesPerCartonSnapshot > 0) {
                            p.totalPiecesAdded.toDouble() / p.piecesPerCartonSnapshot.toDouble()
                        } else {
                            p.cartonsBought.toDouble()
                        }
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("itemId", p.itemId)
                            put("itemName", itemName)
                            put("date", p.dateIso.take(10))
                            put("dateIso", p.dateIso)
                            put("cartons", cartonEquiv)
                            put("cartonsBought", p.cartonsBought)
                            put("loosePiecesBought", p.loosePiecesBought)
                            put("piecesPerCartonSnapshot", p.piecesPerCartonSnapshot)
                            put("totalPiecesAdded", p.totalPiecesAdded)
                            put("totalPaid", p.totalPaidBirr)
                            put("totalPaidBirr", p.totalPaidBirr)
                            put("note", p.supplierNote)
                            put("supplierNote", p.supplierNote)
                            put("updatedAt", p.updatedAt)
                            put("isDeleted", p.isDeleted)
                        })
                    }
                })

                put("sales", JSONArray().apply {
                    pendingSales.forEach { s ->
                        val itemName = itemNamesById[s.itemId] ?: s.itemId
                        val noteSuffix = buildString {
                            if (s.paymentMethod.isNotBlank() && s.paymentMethod != "Cash") {
                                append(s.paymentMethod)
                            }
                            if (s.note.isNotBlank()) {
                                if (isNotEmpty()) append(" - ")
                                append(s.note)
                            }
                        }
                        val soldByLabel = if (noteSuffix.isNotBlank()) "${s.soldBy} ($noteSuffix)" else s.soldBy
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("itemId", s.itemId)
                            put("itemName", itemName)
                            put("date", s.dateIso.take(10))
                            put("dateIso", s.dateIso)
                            put("pieces", s.piecesSold)
                            put("piecesSold", s.piecesSold)
                            put("priceSold", s.soldPricePerPieceBirr)
                            put("soldPricePerPieceBirr", s.soldPricePerPieceBirr)
                            put("normalPriceSnapshotBirr", s.normalPriceSnapshotBirr)
                            put("costPerPieceSnapshotBirr", s.costPerPieceSnapshotBirr)
                            put("totalRevenueBirr", s.totalRevenueBirr)
                            put("grossProfitBirr", s.grossProfitBirr)
                            put("soldBy", soldByLabel)
                            put("paymentMethod", s.paymentMethod)
                            put("note", s.note)
                            put("updatedAt", s.updatedAt)
                            put("isDeleted", s.isDeleted)
                        })
                    }
                })
            }

            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(url)
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    markAllStatus(pendingItems, pendingPurchases, pendingSales, SyncStatus.ERROR.name)
                    return@withContext SyncResult.Failure("Server returned HTTP ${response.code}")
                }

                markAllStatus(pendingItems, pendingPurchases, pendingSales, SyncStatus.SYNCED.name)
                val nowStr = InventoryCalculator.formatReadableTimeEat(System.currentTimeMillis())
                prefs.setLastSyncTime(nowStr)
                return@withContext SyncResult.Success(totalCount, "Synced $totalCount records to Google Sheets.")
            }
        } catch (e: Exception) {
            markAllStatus(pendingItems, pendingPurchases, pendingSales, SyncStatus.ERROR.name)
            return@withContext SyncResult.Failure("Offline or connection error: ${e.localizedMessage ?: "Failed"}")
        }
    }

    private suspend fun markAllStatus(
        items: List<ItemEntity>,
        purchases: List<PurchaseEntity>,
        sales: List<SaleEntity>,
        status: String
    ) {
        if (items.isNotEmpty()) dao.updateItemsSyncStatus(items.map { it.id }, status)
        if (purchases.isNotEmpty()) dao.updatePurchasesSyncStatus(purchases.map { it.id }, status)
        if (sales.isNotEmpty()) dao.updateSalesSyncStatus(sales.map { it.id }, status)
    }
}
