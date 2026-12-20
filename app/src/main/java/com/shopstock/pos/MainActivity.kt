package com.shopstock.pos

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.shopstock.pos.data.*
import com.shopstock.pos.ui.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = AppDatabase.getDatabase(applicationContext)
        val dao = db.appDao()
        val prefs = PreferencesManager(applicationContext)
        val syncManager = SyncManager(dao, prefs)

        setContent {
            ShopStockTheme {
                PosAppRoot(dao = dao, prefs = prefs, syncManager = syncManager)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosAppRoot(
    dao: AppDao,
    prefs: PreferencesManager,
    syncManager: SyncManager
) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    val items by dao.observeAllItems().collectAsState(initial = emptyList())
    val purchases by dao.observeAllPurchases().collectAsState(initial = emptyList())
    val sales by dao.observeAllSales().collectAsState(initial = emptyList())

    val itemsWithStock = remember(items, purchases, sales) {
        InventoryCalculator.computeItemsWithStock(items, purchases, sales)
    }

    val pendingCount = remember(items, purchases, sales) {
        items.count { it.syncStatus != SyncStatus.SYNCED.name } +
                purchases.count { it.syncStatus != SyncStatus.SYNCED.name } +
                sales.count { it.syncStatus != SyncStatus.SYNCED.name }
    }

    val emptyCart: Map<String, Int> = emptyMap()
    val emptyPrices: Map<String, Double> = emptyMap()
    var selectedTab by remember { mutableIntStateOf(0) }
    var cart by remember { mutableStateOf(emptyCart) }
    var customPrices by remember { mutableStateOf(emptyPrices) }
    var isOwnerUnlocked by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var lastSyncTime by remember { mutableStateOf(prefs.getLastSyncTime()) }
    var webAppUrl by remember { mutableStateOf(prefs.getWebAppUrl()) }
    var isDefaultPin by remember { mutableStateOf(prefs.isDefaultPin()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("20s Electric", fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(8.dp))
                        val pillColor = if (pendingCount > 0) AmberWarning else EmeraldGreen
                        Surface(
                            color = pillColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (pendingCount > 0) "$pendingCount Pending" else "Synced",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = pillColor
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (isOwnerUnlocked) {
                            isOwnerUnlocked = false
                            Toast.makeText(context, "Owner mode locked", Toast.LENGTH_SHORT).show()
                        } else {
                            showPinDialog = true
                        }
                    }) {
                        Icon(
                            imageVector = if (isOwnerUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = "Owner Lock",
                            tint = if (isOwnerUnlocked) EmeraldGreen else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.PointOfSale, contentDescription = "Sell") },
                    label = { Text("Sell") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Inventory2, contentDescription = "Stock") },
                    label = { Text("Stock") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Assessment, contentDescription = "Reports") },
                    label = { Text("Reports") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.CloudSync, contentDescription = "Sync") },
                    label = { Text("Sync") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            when (selectedTab) {
                0 -> SalesCheckoutScreen(
                    itemsWithStock = itemsWithStock,
                    cart = cart,
                    customPrices = customPrices,
                    isOwnerUnlocked = isOwnerUnlocked,
                    onRequestOwnerUnlock = { showPinDialog = true },
                    onUpdateCart = { itemId, newQty ->
                        if (newQty <= 0) {
                            cart = cart - itemId
                            customPrices = customPrices - itemId
                        } else {
                            cart = cart + (itemId to newQty)
                        }
                    },
                    onUpdateCustomPrice = { itemId, newPrice ->
                        customPrices = if (newPrice == null) {
                            customPrices - itemId
                        } else {
                            customPrices + (itemId to newPrice)
                        }
                    },
                    onClearCart = {
                        cart = emptyCart
                        customPrices = emptyPrices
                    },
                    onCheckout = { soldBy, paymentMethod, note ->
                        scope.launch {
                            val nowEat = InventoryCalculator.nowIsoEat()
                            for ((itemId, qty) in cart) {
                                val stockInfo = itemsWithStock.find { it.item.id == itemId }
                                if (stockInfo != null && qty > 0) {
                                    val unitPrice = customPrices[itemId] ?: stockInfo.item.normalSellPriceBirr
                                    dao.upsertSale(
                                        SaleEntity(
                                            itemId = itemId,
                                            dateIso = nowEat,
                                            piecesSold = qty,
                                            soldPricePerPieceBirr = unitPrice,
                                            normalPriceSnapshotBirr = stockInfo.item.normalSellPriceBirr,
                                            costPerPieceSnapshotBirr = stockInfo.weightedAvgCostBirr,
                                            soldBy = soldBy,
                                            paymentMethod = paymentMethod,
                                            note = note.trim()
                                        )
                                    )
                                }
                            }
                            cart = emptyCart
                            customPrices = emptyPrices
                            Toast.makeText(context, "Sale recorded ($paymentMethod)!", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                1 -> InventoryScreen(
                    itemsWithStock = itemsWithStock,
                    isOwnerUnlocked = isOwnerUnlocked,
                    onRequestOwnerUnlock = { showPinDialog = true },
                    onAddPurchase = { purchase ->
                        scope.launch {
                            dao.upsertPurchase(purchase)
                            Toast.makeText(context, "Restock saved!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onAddNewItem = { newItem ->
                        scope.launch {
                            dao.upsertItem(newItem)
                            Toast.makeText(context, "Product added!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onUpdateItem = { updatedItem ->
                        scope.launch {
                            dao.upsertItem(
                                updatedItem.copy(
                                    updatedAt = System.currentTimeMillis(),
                                    syncStatus = SyncStatus.PENDING.name
                                )
                            )
                            Toast.makeText(context, "Stock updated!", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                2 -> ReportsScreen(
                    sales = sales,
                    itemsWithStock = itemsWithStock,
                    isOwnerUnlocked = isOwnerUnlocked,
                    onRequestOwnerUnlock = { showPinDialog = true },
                    onDeleteSale = { saleId ->
                        scope.launch {
                            dao.softDeleteSale(saleId)
                            Toast.makeText(context, "Sale voided", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                3 -> SyncSettingsScreen(
                    pendingCount = pendingCount,
                    lastSyncTime = lastSyncTime,
                    webAppUrl = webAppUrl,
                    isDefaultPin = isDefaultPin,
                    isOwnerUnlocked = isOwnerUnlocked,
                    isSyncing = isSyncing,
                    statusMessage = syncMessage,
                    onSaveUrl = { newUrl ->
                        prefs.setWebAppUrl(newUrl)
                        webAppUrl = prefs.getWebAppUrl()
                        Toast.makeText(context, "Web App URL saved", Toast.LENGTH_SHORT).show()
                    },
                    onChangePin = { newPin ->
                        prefs.setOwnerPin(newPin)
                        isDefaultPin = prefs.isDefaultPin()
                        Toast.makeText(context, "Owner PIN updated!", Toast.LENGTH_SHORT).show()
                    },
                    onTriggerSync = {
                        scope.launch {
                            isSyncing = true
                            syncMessage = null
                            when (val result = syncManager.syncPendingRecords()) {
                                is SyncResult.Success -> {
                                    syncMessage = result.message
                                    lastSyncTime = prefs.getLastSyncTime()
                                }
                                is SyncResult.Failure -> {
                                    syncMessage = result.error
                                }
                            }
                            isSyncing = false
                        }
                    },
                    onToggleOwnerLock = {
                        if (isOwnerUnlocked) isOwnerUnlocked = false else showPinDialog = true
                    }
                )
            }
        }
    }

    if (showPinDialog) {
        var enteredPin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Enter Owner PIN") },
            text = {
                Column {
                    OutlinedTextField(
                        value = enteredPin,
                        onValueChange = {
                            enteredPin = it.filter { ch -> ch.isDigit() }
                            pinError = false
                        },
                        label = { Text("PIN (Default: 1234)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = pinError,
                        singleLine = true
                    )
                    if (pinError) {
                        Text("Incorrect PIN", color = AlertRed, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (enteredPin == prefs.getOwnerPin()) {
                        isOwnerUnlocked = true
                        showPinDialog = false
                        Toast.makeText(context, "Owner Mode Unlocked", Toast.LENGTH_SHORT).show()
                    } else {
                        pinError = true
                    }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }
}
