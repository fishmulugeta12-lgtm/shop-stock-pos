package com.shopstock.pos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.shopstock.pos.data.*
import com.shopstock.pos.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = AppDatabase.getDatabase(applicationContext)
        val dao = db.appDao()
        val prefs = PreferencesManager(applicationContext)
        val syncManager = SyncManager(dao, prefs)

        // First launch only: put the shop's starter product list in.
        lifecycleScope.launch {
            if (!prefs.isSeeded()) {
                if (dao.countItems() == 0) dao.insertSeedItems(SeedData.starterItems)
                prefs.setSeeded()
            }
        }

        setContent {
            ShopStockTheme {
                PosAppRoot(dao = dao, prefs = prefs, syncManager = syncManager)
            }
        }
    }
}

/** Lets the shopping cart survive screen rotation / the app being paused. */
private val CartSaver = Saver<MutableState<Map<String, Int>>, ArrayList<String>>(
    save = { state -> ArrayList(state.value.map { "${it.key}|${it.value}" }) },
    restore = { saved ->
        mutableStateOf(
            saved.mapNotNull { entry ->
                val parts = entry.split("|")
                val qty = parts.getOrNull(1)?.toIntOrNull()
                if (parts.size == 2 && qty != null) parts[0] to qty else null
            }.toMap()
        )
    }
)

private const val OWNER_AUTO_LOCK_MS = 10 * 60 * 1000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosAppRoot(
    dao: AppDao,
    prefs: PreferencesManager,
    syncManager: SyncManager
) {
    val scope = rememberCoroutineScope()

    val allItems by dao.observeEveryItem().collectAsState(initial = emptyList())
    val purchases by dao.observeEveryPurchase().collectAsState(initial = emptyList())
    val sales by dao.observeEverySale().collectAsState(initial = emptyList())

    val itemsWithStock = remember(allItems, purchases, sales) {
        InventoryCalculator.computeItemsWithStock(allItems, purchases, sales)
    }
    val itemNames = remember(allItems) { allItems.associate { it.id to it.name } }
    val pendingCount = remember(allItems, purchases, sales) {
        allItems.count { it.syncStatus != SyncStatus.SYNCED.name } +
                purchases.count { it.syncStatus != SyncStatus.SYNCED.name } +
                sales.count { it.syncStatus != SyncStatus.SYNCED.name }
    }
    val lowStockCount = itemsWithStock.count { it.level() != StockLevel.OK }

    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var cart by rememberSaveable(saver = CartSaver) { mutableStateOf<Map<String, Int>>(emptyMap()) }

    var isOwnerUnlocked by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }

    var isSyncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var lastSyncTime by remember { mutableStateOf(prefs.getLastSyncTime()) }
    var webAppUrl by remember { mutableStateOf(prefs.getWebAppUrl()) }
    var syncSecret by remember { mutableStateOf(prefs.getSyncSecret()) }
    var staffNames by remember { mutableStateOf(prefs.getStaffNames()) }

    // "Today" must roll over at midnight even if the app stays open all night.
    var today by remember { mutableStateOf(InventoryCalculator.todayDateEat()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            today = InventoryCalculator.todayDateEat()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    fun say(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    // ---- Owner mode locks itself: when the app is left, and after 10 minutes ----
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) isOwnerUnlocked = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(isOwnerUnlocked) {
        if (isOwnerUnlocked) {
            delay(OWNER_AUTO_LOCK_MS)
            isOwnerUnlocked = false
        }
    }

    BackHandler(enabled = selectedTab != 0) { selectedTab = 0 }

    // ---- Backup ----
    suspend fun runSync(): Boolean {
        if (isSyncing) return true
        isSyncing = true
        try {
            return when (val result = syncManager.syncPendingRecords()) {
                is SyncResult.Success -> {
                    syncMessage = result.message
                    lastSyncTime = prefs.getLastSyncTime()
                    true
                }
                is SyncResult.Failure -> {
                    syncMessage = result.error
                    false
                }
            }
        } finally {
            isSyncing = false
        }
    }

    // Automatic backup: checks every few seconds, backs up whenever something is waiting.
    val latestPending by rememberUpdatedState(pendingCount)
    val canSync = webAppUrl.startsWith("https://")
    LaunchedEffect(canSync) {
        if (!canSync) return@LaunchedEffect
        var retryNotBefore = 0L
        while (true) {
            delay(5_000)
            if (latestPending > 0 && System.currentTimeMillis() >= retryNotBefore) {
                val ok = runSync()
                if (!ok) retryNotBefore = System.currentTimeMillis() + 60_000
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("20s Electric", fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(10.dp))
                        val (label, color, icon) = when {
                            !canSync -> Triple("Backup off", AmberWarning, Icons.Default.CloudOff)
                            isSyncing -> Triple("Backing up…", DeepTeal, Icons.Default.CloudSync)
                            pendingCount > 0 -> Triple("$pendingCount waiting", AmberWarning, Icons.Default.CloudSync)
                            else -> Triple("Backed up", EmeraldGreen, Icons.Default.CloudDone)
                        }
                        StatusChip(label, color, icon, onClick = { selectedTab = 3 })
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (isOwnerUnlocked) {
                            isOwnerUnlocked = false
                            say("Owner mode is off")
                        } else {
                            showPinDialog = true
                        }
                    }) {
                        Icon(
                            imageVector = if (isOwnerUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = if (isOwnerUnlocked) "Lock owner mode" else "Unlock owner mode",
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
                    icon = { Icon(Icons.Default.PointOfSale, contentDescription = null) },
                    label = { Text("Sell") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        BadgedBox(badge = { if (lowStockCount > 0) Badge { Text("$lowStockCount") } }) {
                            Icon(Icons.Default.Inventory2, contentDescription = null)
                        }
                    },
                    label = { Text("Stock") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Payments, contentDescription = null) },
                    label = { Text("Money") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Settings") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            when (selectedTab) {
                0 -> SellScreen(
                    itemsWithStock = itemsWithStock,
                    cart = cart,
                    staffNames = staffNames,
                    lastStaff = prefs.getLastStaff(),
                    isOwnerUnlocked = isOwnerUnlocked,
                    onRequestOwnerUnlock = { showPinDialog = true },
                    onUpdateCart = { itemId, newQty ->
                        cart = if (newQty <= 0) cart - itemId else cart + (itemId to newQty)
                    },
                    onClearCart = { cart = emptyMap() },
                    onReorderItems = { reordered ->
                        scope.launch { dao.upsertItems(reordered); say("Product order saved") }
                    },
                    onCompleteSale = { lines, payment, soldBy ->
                        // Clear the cart straight away so a double tap can never save the sale twice.
                        cart = emptyMap()
                        prefs.setLastStaff(soldBy)
                        val groupId = UUID.randomUUID().toString()
                        val now = InventoryCalculator.nowIsoEat()
                        val rows = lines.filter { it.qty > 0 }.map { line ->
                            SaleEntity(
                                itemId = line.stockItem.item.id,
                                dateIso = now,
                                piecesSold = line.qty,
                                soldPricePerPieceBirr = line.price,
                                normalPriceSnapshotBirr = line.stockItem.item.normalSellPriceBirr,
                                costPerPieceSnapshotBirr = line.stockItem.weightedAvgCostBirr,
                                soldBy = soldBy,
                                saleGroupId = groupId,
                                paymentMethod = payment.name
                            )
                        }
                        if (rows.isNotEmpty()) {
                            scope.launch {
                                dao.upsertSales(rows) // one transaction: all lines or none
                                val total = rows.sumOf { it.totalRevenueBirr }
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Sale saved · ${formatBirr(total)}",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Long
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    dao.softDeleteSaleGroup(groupId, System.currentTimeMillis())
                                }
                            }
                        }
                    }
                )

                1 -> StockScreen(
                    itemsWithStock = itemsWithStock,
                    purchases = purchases,
                    allItems = allItems,
                    isOwnerUnlocked = isOwnerUnlocked,
                    onRequestOwnerUnlock = { showPinDialog = true },
                    onAddPurchase = { purchase ->
                        scope.launch { dao.upsertPurchase(purchase); say("Stock added") }
                    },
                    onVoidPurchase = { id ->
                        scope.launch { dao.softDeletePurchase(id, System.currentTimeMillis()); say("Restock removed") }
                    },
                    onSaveItem = { item ->
                        scope.launch { dao.upsertItem(item); say("Product saved") }
                    },
                    onDeleteItem = { id ->
                        scope.launch { dao.softDeleteItem(id, System.currentTimeMillis()); say("Product removed") }
                    }
                )

                2 -> MoneyScreen(
                    sales = sales,
                    itemNames = itemNames,
                    today = today,
                    isOwnerUnlocked = isOwnerUnlocked,
                    onRequestOwnerUnlock = { showPinDialog = true },
                    onVoidSale = { groupId ->
                        scope.launch {
                            dao.softDeleteSaleGroup(groupId, System.currentTimeMillis())
                            say("Sale removed. Items are back in stock.")
                        }
                    }
                )

                else -> SettingsScreen(
                    pendingCount = pendingCount,
                    lastSyncTime = lastSyncTime,
                    webAppUrl = webAppUrl,
                    syncSecret = syncSecret,
                    staffNames = staffNames,
                    isOwnerUnlocked = isOwnerUnlocked,
                    isSyncing = isSyncing,
                    statusMessage = syncMessage,
                    onSyncNow = { scope.launch { runSync() } },
                    onRestore = {
                        scope.launch {
                            isSyncing = true
                            try {
                                syncMessage = when (val r = syncManager.restoreFromBackup()) {
                                    is SyncResult.Success -> r.message
                                    is SyncResult.Failure -> r.error
                                }
                            } finally {
                                isSyncing = false
                            }
                        }
                    },
                    onSaveConnection = { url, secret ->
                        prefs.setWebAppUrl(url)
                        prefs.setSyncSecret(secret)
                        webAppUrl = prefs.getWebAppUrl()
                        syncSecret = prefs.getSyncSecret()
                        say("Backup link saved")
                    },
                    onChangePin = { newPin ->
                        prefs.setOwnerPin(newPin)
                        say("New PIN saved")
                    },
                    onSaveStaff = { names ->
                        prefs.setStaffNames(names)
                        staffNames = prefs.getStaffNames()
                        say("Names saved")
                    },
                    onToggleOwnerLock = {
                        if (isOwnerUnlocked) isOwnerUnlocked = false else showPinDialog = true
                    }
                )
            }
        }
    }

    if (showPinDialog) {
        OwnerPinDialog(
            prefs = prefs,
            onDismiss = { showPinDialog = false },
            onUnlocked = {
                isOwnerUnlocked = true
                showPinDialog = false
                say("Owner mode is on")
            }
        )
    }
}

@Composable
private fun StatusChip(text: String, color: Color, icon: ImageVector, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        color = color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
