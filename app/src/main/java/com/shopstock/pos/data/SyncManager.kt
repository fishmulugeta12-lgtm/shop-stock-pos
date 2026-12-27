package com.shopstock.pos.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class SyncResult {
    data class Success(val syncedCount: Int, val message: String) : SyncResult()
    data class Failure(val error: String) : SyncResult()
}

/**
 * Backs up to a Google Sheet through the Apps Script in /apps-script/Code.gs.
 * A record is only marked "saved" after the script confirms its id in the reply.
 */
class SyncManager(
    private val dao: AppDao,
    private val prefs: PreferencesManager
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val mutex = Mutex()

    private fun isLinkUsable(url: String) = url.startsWith("https://")

    // ------------------------------------------------------------------ BACK UP

    suspend fun syncPendingRecords(): SyncResult = withContext(Dispatchers.IO) {
        val url = prefs.getWebAppUrl()
        if (!isLinkUsable(url)) {
            return@withContext SyncResult.Failure("Backup is not set up yet. The owner can add the backup link in Settings.")
        }
        if (!mutex.tryLock()) {
            return@withContext SyncResult.Failure("A backup is already running.")
        }
        try {
            val pendingItems = dao.getPendingItems()
            val pendingPurchases = dao.getPendingPurchases()
            val pendingSales = dao.getPendingSales()
            val total = pendingItems.size + pendingPurchases.size + pendingSales.size
            if (total == 0) {
                return@withContext SyncResult.Success(0, "Everything is already backed up.")
            }

            val names = dao.getEveryItem().associate { it.id to it.name }
            val payload = buildPayload(pendingItems, pendingPurchases, pendingSales, names)
            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder().url(url).post(body).build()

            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext SyncResult.Failure("The backup server had a problem (code ${response.code}). Try again later.")
                }
                val json = parseJson(text)
                    ?: return@withContext SyncResult.Failure(BAD_LINK_MESSAGE)
                if (!json.optBoolean("ok", false)) {
                    return@withContext SyncResult.Failure(friendlyServerError(json.optString("error")))
                }

                val synced = json.optJSONObject("synced")
                val itemIds = idSet(synced?.optJSONArray("items"))
                val purchaseIds = idSet(synced?.optJSONArray("purchases"))
                val saleIds = idSet(synced?.optJSONArray("sales"))

                var saved = 0
                pendingItems.filter { it.id in itemIds }.forEach { dao.markItemSynced(it.id, it.updatedAt); saved++ }
                pendingPurchases.filter { it.id in purchaseIds }.forEach { dao.markPurchaseSynced(it.id, it.updatedAt); saved++ }
                pendingSales.filter { it.id in saleIds }.forEach { dao.markSaleSynced(it.id, it.updatedAt); saved++ }

                if (saved == 0) {
                    return@withContext SyncResult.Failure("The backup did not confirm any records. Please check the backup link.")
                }
                prefs.setLastSyncTime(InventoryCalculator.formatReadableTimeEat(System.currentTimeMillis()))
                val msg = if (saved == total) "Backed up $saved changes." else "Backed up $saved of $total changes. The rest will retry."
                return@withContext SyncResult.Success(saved, msg)
            }
        } catch (e: IOException) {
            return@withContext SyncResult.Failure("No internet right now. Your work is safe on this phone and will back up later.")
        } catch (e: Exception) {
            return@withContext SyncResult.Failure("Backup failed: ${e.localizedMessage ?: "unknown problem"}")
        } finally {
            mutex.unlock()
        }
    }

    private fun buildPayload(
        items: List<ItemEntity>,
        purchases: List<PurchaseEntity>,
        sales: List<SaleEntity>,
        names: Map<String, String>
    ): JSONObject = JSONObject().apply {
        put("token", prefs.getSyncSecret())
        put("timezone", "Africa/Addis_Ababa")
        put("sentAt", InventoryCalculator.nowIsoEat())

        put("items", JSONArray().apply {
            items.forEach { item ->
                put(JSONObject().apply {
                    put("id", item.id)
                    put("sku", item.sku)
                    put("name", item.name)
                    put("piecesPerCarton", item.piecesPerCarton)
                    put("normalSellPriceBirr", item.normalSellPriceBirr)
                    put("minStockLevel", item.minStockLevel)
                    put("openingStockPieces", item.openingStockPieces)
                    put("openingCostPerPieceBirr", item.openingCostPerPieceBirr)
                    put("sortOrder", item.sortOrder)
                    put("updatedAt", item.updatedAt)
                    put("isDeleted", item.isDeleted)
                })
            }
        })

        put("purchases", JSONArray().apply {
            purchases.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("itemId", p.itemId)
                    put("itemName", names[p.itemId] ?: "")
                    put("dateIso", p.dateIso)
                    put("cartonsBought", p.cartonsBought)
                    put("loosePiecesBought", p.loosePiecesBought)
                    put("piecesPerCartonSnapshot", p.piecesPerCartonSnapshot)
                    put("totalPiecesAdded", p.totalPiecesAdded)
                    put("totalPaidBirr", p.totalPaidBirr)
                    put("supplierNote", p.supplierNote)
                    put("updatedAt", p.updatedAt)
                    put("isDeleted", p.isDeleted)
                })
            }
        })

        put("sales", JSONArray().apply {
            sales.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("saleGroupId", s.saleGroupId)
                    put("itemId", s.itemId)
                    put("itemName", names[s.itemId] ?: "")
                    put("dateIso", s.dateIso)
                    put("piecesSold", s.piecesSold)
                    put("soldPricePerPieceBirr", s.soldPricePerPieceBirr)
                    put("normalPriceSnapshotBirr", s.normalPriceSnapshotBirr)
                    put("costPerPieceSnapshotBirr", s.costPerPieceSnapshotBirr)
                    put("totalRevenueBirr", s.totalRevenueBirr)
                    put("grossProfitBirr", s.grossProfitBirr)
                    put("paymentMethod", s.paymentMethod)
                    put("soldBy", s.soldBy)
                    put("updatedAt", s.updatedAt)
                    put("isDeleted", s.isDeleted)
                })
            }
        })
    }

    // ------------------------------------------------------------------ RESTORE

    /** Copies everything from the Google Sheet onto this phone (newer record wins). */
    suspend fun restoreFromBackup(): SyncResult = withContext(Dispatchers.IO) {
        val url = prefs.getWebAppUrl()
        if (!isLinkUsable(url)) {
            return@withContext SyncResult.Failure("Backup is not set up yet. Add the backup link first.")
        }
        val httpUrl = url.toHttpUrlOrNull()
            ?: return@withContext SyncResult.Failure(BAD_LINK_MESSAGE)
        if (!mutex.tryLock()) {
            return@withContext SyncResult.Failure("A backup is already running. Try again in a moment.")
        }
        try {
            val request = Request.Builder()
                .url(
                    httpUrl.newBuilder()
                        .addQueryParameter("action", "pull")
                        .addQueryParameter("token", prefs.getSyncSecret())
                        .build()
                )
                .get()
                .build()

            val slowClient = client.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()
            slowClient.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext SyncResult.Failure("The backup server had a problem (code ${response.code}).")
                }
                val json = parseJson(text)
                    ?: return@withContext SyncResult.Failure(BAD_LINK_MESSAGE)
                if (!json.optBoolean("ok", false)) {
                    return@withContext SyncResult.Failure(friendlyServerError(json.optString("error")))
                }

                val localItems = dao.getEveryItem().associateBy { it.id }
                val localPurchases = dao.getEveryPurchase().associateBy { it.id }
                val localSales = dao.getEverySale().associateBy { it.id }

                val items = objects(json.optJSONArray("items")).mapNotNull { parseItem(it) }
                    .filter { r -> (localItems[r.id]?.updatedAt ?: -1L) < r.updatedAt }
                val purchases = objects(json.optJSONArray("purchases")).mapNotNull { parsePurchase(it) }
                    .filter { r -> (localPurchases[r.id]?.updatedAt ?: -1L) < r.updatedAt }
                val sales = objects(json.optJSONArray("sales")).mapNotNull { parseSale(it) }
                    .filter { r -> (localSales[r.id]?.updatedAt ?: -1L) < r.updatedAt }

                if (items.isNotEmpty()) dao.upsertItems(items)
                if (purchases.isNotEmpty()) dao.upsertPurchases(purchases)
                if (sales.isNotEmpty()) dao.upsertSales(sales)

                val count = items.size + purchases.size + sales.size
                return@withContext SyncResult.Success(
                    count,
                    if (count == 0) "This phone already has everything from the backup."
                    else "Restored ${items.size} products, ${purchases.size} restocks and ${sales.size} sale lines."
                )
            }
        } catch (e: IOException) {
            return@withContext SyncResult.Failure("No internet right now. Try again when you are online.")
        } catch (e: Exception) {
            return@withContext SyncResult.Failure("Restore failed: ${e.localizedMessage ?: "unknown problem"}")
        } finally {
            mutex.unlock()
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun parseJson(text: String): JSONObject? =
        try { JSONObject(text) } catch (e: Exception) { null }

    private fun objects(arr: JSONArray?): List<JSONObject> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    private fun idSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        return (0 until arr.length()).map { arr.optString(it) }.toSet()
    }

    private fun parseItem(o: JSONObject): ItemEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return ItemEntity(
            id = id,
            sku = o.optString("sku"),
            name = o.optString("name"),
            piecesPerCarton = o.optInt("piecesPerCarton", 1).coerceAtLeast(1),
            normalSellPriceBirr = o.optDouble("normalSellPriceBirr", 0.0),
            minStockLevel = o.optInt("minStockLevel", 5),
            openingStockPieces = o.optInt("openingStockPieces", 0),
            openingCostPerPieceBirr = o.optDouble("openingCostPerPieceBirr", 0.0),
            sortOrder = o.optInt("sortOrder", 0),
            updatedAt = o.optLong("updatedAt", 0L),
            syncStatus = SyncStatus.SYNCED.name,
            isDeleted = o.optBoolean("isDeleted", false)
        )
    }

    private fun parsePurchase(o: JSONObject): PurchaseEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return PurchaseEntity(
            id = id,
            itemId = o.optString("itemId"),
            dateIso = o.optString("dateIso"),
            cartonsBought = o.optInt("cartonsBought", 0),
            loosePiecesBought = o.optInt("loosePiecesBought", 0),
            piecesPerCartonSnapshot = o.optInt("piecesPerCartonSnapshot", 1).coerceAtLeast(1),
            totalPaidBirr = o.optDouble("totalPaidBirr", 0.0),
            supplierNote = o.optString("supplierNote"),
            updatedAt = o.optLong("updatedAt", 0L),
            syncStatus = SyncStatus.SYNCED.name,
            isDeleted = o.optBoolean("isDeleted", false)
        )
    }

    private fun parseSale(o: JSONObject): SaleEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return SaleEntity(
            id = id,
            itemId = o.optString("itemId"),
            dateIso = o.optString("dateIso"),
            piecesSold = o.optInt("piecesSold", 0),
            soldPricePerPieceBirr = o.optDouble("soldPricePerPieceBirr", 0.0),
            normalPriceSnapshotBirr = o.optDouble("normalPriceSnapshotBirr", 0.0),
            costPerPieceSnapshotBirr = o.optDouble("costPerPieceSnapshotBirr", 0.0),
            soldBy = o.optString("soldBy").ifBlank { "Helper" },
            updatedAt = o.optLong("updatedAt", 0L),
            syncStatus = SyncStatus.SYNCED.name,
            isDeleted = o.optBoolean("isDeleted", false),
            saleGroupId = o.optString("saleGroupId"),
            paymentMethod = PaymentMethod.fromName(o.optString("paymentMethod")).name
        )
    }

    private fun friendlyServerError(code: String): String = when (code) {
        "unauthorized" -> "The secret code does not match the one in the Google Sheet script. Ask the owner to check it in Settings."
        "busy" -> "The backup sheet is busy. Try again in a minute."
        else -> "The backup sheet reported a problem${if (code.isBlank()) "." else ": $code"}"
    }

    private companion object {
        const val BAD_LINK_MESSAGE =
            "The backup link did not answer correctly. Check the link, and that the script is shared with \"Anyone\"."
    }
}
