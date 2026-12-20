package com.shopstock.pos.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [ItemEntity::class, PurchaseEntity::class, SaleEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sales ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'Cash'")
                db.execSQL("ALTER TABLE sales ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "shop_stock_pos_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(SeedCallback())
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class SeedCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    CoroutineScope(Dispatchers.IO).launch {
                        // Initial normalized starter catalog (can be updated via Sync/Import)
                        val starterItems = listOf(
                            ItemEntity(id = "sku-sinu-plug", sku = "SKU-001", name = "Sinu Plug", piecesPerCarton = 12, normalSellPriceBirr = 180.0, minStockLevel = 10, openingStockPieces = 48, openingCostPerPieceBirr = 138.0),
                            ItemEntity(id = "sku-led-bt", sku = "SKU-002", name = "LED Bluetooth Ceiling Light", piecesPerCarton = 6, normalSellPriceBirr = 6000.0, minStockLevel = 3, openingStockPieces = 2, openingCostPerPieceBirr = 4800.0),
                            ItemEntity(id = "sku-led-400", sku = "SKU-003", name = "LED 400 Size Panel", piecesPerCarton = 10, normalSellPriceBirr = 5000.0, minStockLevel = 4, openingStockPieces = 3, openingCostPerPieceBirr = 3900.0),
                            ItemEntity(id = "sku-20w", sku = "SKU-004", name = "20W Panel Light", piecesPerCarton = 20, normalSellPriceBirr = 450.0, minStockLevel = 8, openingStockPieces = 5, openingCostPerPieceBirr = 310.0),
                            ItemEntity(id = "sku-chint-32", sku = "SKU-005", name = "Chint 32A Breaker", piecesPerCarton = 12, normalSellPriceBirr = 380.0, minStockLevel = 6, openingStockPieces = 4, openingCostPerPieceBirr = 260.0),
                            ItemEntity(id = "sku-spot", sku = "SKU-006", name = "Spot Light", piecesPerCarton = 24, normalSellPriceBirr = 220.0, minStockLevel = 10, openingStockPieces = 6, openingCostPerPieceBirr = 150.0),
                            ItemEntity(id = "sku-star-triple", sku = "SKU-007", name = "Star Triple Socket", piecesPerCarton = 15, normalSellPriceBirr = 320.0, minStockLevel = 6, openingStockPieces = 4, openingCostPerPieceBirr = 220.0),
                            ItemEntity(id = "sku-songru-plug", sku = "SKU-008", name = "Songru Plug", piecesPerCarton = 20, normalSellPriceBirr = 150.0, minStockLevel = 10, openingStockPieces = 0, openingCostPerPieceBirr = 105.0)
                        )
                        database.appDao().insertSeedItems(starterItems)
                    }
                }
            }
        }
    }
}
