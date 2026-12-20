package com.shopstock.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shopstock.pos.data.*
import java.util.Locale

fun formatBirr(amount: Double): String = String.format(Locale.US, "%,.0f ETB", amount)

// --- 1. HELPER CHECKOUT GRID SCREEN ---
@Composable
fun SalesCheckoutScreen(
    itemsWithStock: List<ItemWithStock>,
    cart: Map<String, Int>,
    customPrices: Map<String, Double>,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onUpdateCart: (itemId: String, newQty: Int) -> Unit,
    onUpdateCustomPrice: (itemId: String, newPrice: Double?) -> Unit,
    onClearCart: () -> Unit,
    onCheckout: (soldBy: String, paymentMethod: String, note: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var bulkEditItem by remember { mutableStateOf<ItemWithStock?>(null) }
    var showCheckoutDialog by remember { mutableStateOf(false) }

    val filteredItems = remember(itemsWithStock, searchQuery) {
        if (searchQuery.isBlank()) itemsWithStock
        else itemsWithStock.filter {
            it.item.name.contains(searchQuery, ignoreCase = true) ||
                    it.item.sku.contains(searchQuery, ignoreCase = true)
        }
    }

    val totalItemsInCart = cart.values.sum()
    val totalBirr = cart.entries.sumOf { (id, qty) ->
        val normalPrice = itemsWithStock.find { it.item.id == id }?.item?.normalSellPriceBirr ?: 0.0
        val unitPrice = customPrices[id] ?: normalPrice
        unitPrice * qty
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            placeholder = { Text("Quick filter by name or SKU...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(filteredItems, key = { it.item.id }) { stockItem ->
                val qtyInCart = cart[stockItem.item.id] ?: 0
                val projectedStock = stockItem.currentStockPieces - qtyInCart
                val effectivePrice = customPrices[stockItem.item.id] ?: stockItem.item.normalSellPriceBirr
                val isDiscounted = effectivePrice < stockItem.item.normalSellPriceBirr - 0.01

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateCart(stockItem.item.id, qtyInCart + 1) },
                    shape = RoundedCornerShape(14.dp),
                    border = if (qtyInCart > 0) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stockItem.item.sku,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val badgeColor = when {
                                projectedStock < 0 -> AlertRed
                                stockItem.isLowStock -> AmberWarning
                                else -> EmeraldGreen
                            }
                            Surface(
                                color = badgeColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "$projectedStock pcs",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stockItem.item.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.height(44.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = formatBirr(effectivePrice),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isDiscounted) AmberWarning else MaterialTheme.colorScheme.primary
                            )
                            if (isDiscounted) {
                                Text(
                                    text = "DISC",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberWarning
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FilledTonalIconButton(
                                onClick = { if (qtyInCart > 0) onUpdateCart(stockItem.item.id, qtyInCart - 1) },
                                modifier = Modifier.size(34.dp),
                                enabled = qtyInCart > 0
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Minus", modifier = Modifier.size(18.dp))
                            }

                            Surface(
                                modifier = Modifier
                                    .clickable { bulkEditItem = stockItem }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(6.dp),
                                color = if (qtyInCart > 0) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                            ) {
                                Text(
                                    text = if (qtyInCart > 0) "$qtyInCart" else "Qty/Price",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = if (qtyInCart > 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (qtyInCart > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            FilledIconButton(
                                onClick = { onUpdateCart(stockItem.item.id, qtyInCart + 1) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Plus", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        if (totalItemsInCart > 0) {
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "$totalItemsInCart pcs selected",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatBirr(totalBirr),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldGreen
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onClearCart) {
                            Text("Clear")
                        }
                        Button(
                            onClick = { showCheckoutDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Complete", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Bulk Quantity + Custom Unit Price Dialog
    bulkEditItem?.let { target ->
        var qtyInput by remember { mutableStateOf((cart[target.item.id] ?: 1).toString()) }
        val startPrice = customPrices[target.item.id] ?: target.item.normalSellPriceBirr
        var priceInput by remember { mutableStateOf(String.format(Locale.US, "%.0f", startPrice)) }

        val parsedPrice = priceInput.toDoubleOrNull() ?: target.item.normalSellPriceBirr
        val isLoweringPrice = parsedPrice < target.item.normalSellPriceBirr - 0.01

        AlertDialog(
            onDismissRequest = { bulkEditItem = null },
            title = { Text(target.item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = qtyInput,
                        onValueChange = { qtyInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Pieces sold") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = priceInput,
                        onValueChange = { priceInput = it },
                        label = { Text("Unit price (Normal: ${formatBirr(target.item.normalSellPriceBirr)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    if (isLoweringPrice && !isOwnerUnlocked) {
                        Text(
                            text = "Note: Lowering below normal price requires Owner PIN.",
                            color = AmberWarning,
                            style = MaterialTheme.typography.labelSmall
                        )
                    } else if (isLoweringPrice) {
                        Text(
                            text = "Discounted sale will be flagged in Reports.",
                            color = AmberWarning,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsedQty = qtyInput.toIntOrNull() ?: 0
                    if (isLoweringPrice && !isOwnerUnlocked) {
                        onRequestOwnerUnlock()
                        bulkEditItem = null
                        return@Button
                    }
                    onUpdateCart(target.item.id, parsedQty)
                    if (parsedPrice > 0 && kotlin.math.abs(parsedPrice - target.item.normalSellPriceBirr) > 0.01) {
                        onUpdateCustomPrice(target.item.id, parsedPrice)
                    } else {
                        onUpdateCustomPrice(target.item.id, null)
                    }
                    bulkEditItem = null
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { bulkEditItem = null }) { Text("Cancel") }
            }
        )
    }

    // Checkout Payment Method / Seller / Credit Note Dialog
    if (showCheckoutDialog) {
        var selectedPayment by remember { mutableStateOf("Cash") }
        var selectedSeller by remember { mutableStateOf("Me") }
        var customerNote by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCheckoutDialog = false },
            title = { Text("Complete Sale — ${formatBirr(totalBirr)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Payment Method", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Cash", "Telebirr", "Credit").forEach { method ->
                            FilterChip(
                                selected = selectedPayment == method,
                                onClick = { selectedPayment = method },
                                label = { Text(if (method == "Credit") "Credit (Dube)" else method) }
                            )
                        }
                    }

                    Text("Sold By", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Me", "Brother", "Helper").forEach { person ->
                            FilterChip(
                                selected = selectedSeller == person,
                                onClick = { selectedSeller = person },
                                label = { Text(person) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customerNote,
                        onValueChange = { customerNote = it },
                        label = {
                            Text(if (selectedPayment == "Credit") "Customer Name (Required for Credit)" else "Note (optional)")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedPayment != "Credit" || customerNote.isNotBlank(),
                    onClick = {
                        onCheckout(selectedSeller, selectedPayment, customerNote)
                        showCheckoutDialog = false
                    }
                ) { Text("Save Sale") }
            },
            dismissButton = {
                TextButton(onClick = { showCheckoutDialog = false }) { Text("Cancel") }
            }
        )
    }
}

// --- 2. INVENTORY, RECOUNT & RESTOCKING SCREEN ---
@Composable
fun InventoryScreen(
    itemsWithStock: List<ItemWithStock>,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onAddPurchase: (PurchaseEntity) -> Unit,
    onAddNewItem: (ItemEntity) -> Unit,
    onUpdateItem: (ItemEntity) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var lowStockOnly by remember { mutableStateOf(false) }
    var restockTarget by remember { mutableStateOf<ItemWithStock?>(null) }
    var recountTarget by remember { mutableStateOf<ItemWithStock?>(null) }
    var showNewItemDialog by remember { mutableStateOf(false) }

    val lowCount = remember(itemsWithStock) { itemsWithStock.count { it.isLowStock } }
    val filteredItems = remember(itemsWithStock, searchQuery, lowStockOnly) {
        itemsWithStock.filter { item ->
            val matchesText = searchQuery.isBlank() ||
                    item.item.name.contains(searchQuery, ignoreCase = true) ||
                    item.item.sku.contains(searchQuery, ignoreCase = true)
            val matchesLow = !lowStockOnly || item.isLowStock
            matchesText && matchesLow
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Stock (${itemsWithStock.size} SKUs)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Button(onClick = {
                if (isOwnerUnlocked) showNewItemDialog = true else onRequestOwnerUnlock()
            }) {
                Icon(if (isOwnerUnlocked) Icons.Default.Add else Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Item")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search items...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !lowStockOnly,
                onClick = { lowStockOnly = false },
                label = { Text("All (${itemsWithStock.size})") }
            )
            FilterChip(
                selected = lowStockOnly,
                onClick = { lowStockOnly = true },
                label = { Text("Low / Negative ($lowCount)") }
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filteredItems, key = { it.item.id }) { stockItem ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${stockItem.item.sku} • ${stockItem.item.name}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Sell: ${formatBirr(stockItem.item.normalSellPriceBirr)} | Avg Cost: ${formatBirr(stockItem.weightedAvgCostBirr)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "1 Carton = ${stockItem.item.piecesPerCarton} pcs | Min: ${stockItem.item.minStockLevel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            val color = when {
                                stockItem.isNegativeStock -> AlertRed
                                stockItem.isLowStock -> AmberWarning
                                else -> EmeraldGreen
                            }
                            Text(
                                text = "${stockItem.currentStockPieces} pcs",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = color
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isOwnerUnlocked) recountTarget = stockItem else onRequestOwnerUnlock()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    if (isOwnerUnlocked) Icons.Default.Edit else Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Recount / Edit", style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { restockTarget = stockItem },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("+ Restock", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    // Recount / Adjust Stock & Edit Price Dialog (Owner PIN protected)
    recountTarget?.let { target ->
        var physicalCountInput by remember { mutableStateOf(target.currentStockPieces.toString()) }
        var sellPriceInput by remember { mutableStateOf(String.format(Locale.US, "%.0f", target.item.normalSellPriceBirr)) }
        var minStockInput by remember { mutableStateOf(target.item.minStockLevel.toString()) }

        val physicalCount = physicalCountInput.toIntOrNull()
        val delta = if (physicalCount != null) physicalCount - target.currentStockPieces else 0

        AlertDialog(
            onDismissRequest = { recountTarget = null },
            title = { Text("Recount & Edit: ${target.item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Current system stock: ${target.currentStockPieces} pcs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = physicalCountInput,
                        onValueChange = { physicalCountInput = it.filter { ch -> ch.isDigit() || ch == '-' } },
                        label = { Text("Physical Shelf Count (pcs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    if (physicalCount != null && delta != 0) {
                        Text(
                            text = "Adjustment: ${if (delta > 0) "+" else ""}$delta pcs",
                            fontWeight = FontWeight.Bold,
                            color = if (delta > 0) EmeraldGreen else AlertRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sellPriceInput,
                            onValueChange = { sellPriceInput = it },
                            label = { Text("Sell Price") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = minStockInput,
                            onValueChange = { minStockInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Min Alert") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = physicalCount != null && (sellPriceInput.toDoubleOrNull() ?: 0.0) > 0,
                    onClick = {
                        val newOpening = target.item.openingStockPieces + delta
                        onUpdateItem(
                            target.item.copy(
                                openingStockPieces = newOpening,
                                normalSellPriceBirr = sellPriceInput.toDoubleOrNull() ?: target.item.normalSellPriceBirr,
                                minStockLevel = (minStockInput.toIntOrNull() ?: target.item.minStockLevel).coerceAtLeast(0)
                            )
                        )
                        recountTarget = null
                    }
                ) { Text("Save Fix") }
            },
            dismissButton = {
                TextButton(onClick = { recountTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Carton & Loose Piece Purchase Dialog
    restockTarget?.let { target ->
        var cartons by remember { mutableStateOf("0") }
        var loosePieces by remember { mutableStateOf("5") }
        var totalPaid by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }

        val c = cartons.toIntOrNull() ?: 0
        val l = loosePieces.toIntOrNull() ?: 0
        val totalAdded = (c * target.item.piecesPerCarton) + l
        val paid = totalPaid.toDoubleOrNull() ?: 0.0
        val unitCost = if (totalAdded > 0) paid / totalAdded else 0.0

        AlertDialog(
            onDismissRequest = { restockTarget = null },
            title = { Text("Restock: ${target.item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pack size: ${target.item.piecesPerCarton} pcs/carton", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = loosePieces,
                            onValueChange = { loosePieces = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Loose Pcs") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = cartons,
                            onValueChange = { cartons = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Cartons") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    OutlinedTextField(
                        value = totalPaid,
                        onValueChange = { totalPaid = it },
                        label = { Text("Total Paid (ETB)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Supplier note (optional)") },
                        singleLine = true
                    )
                    if (totalAdded > 0 && paid > 0) {
                        Text(
                            text = "Adding $totalAdded pcs @ ${formatBirr(unitCost)}/pc",
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = totalAdded > 0 && paid > 0,
                    onClick = {
                        onAddPurchase(
                            PurchaseEntity(
                                itemId = target.item.id,
                                dateIso = InventoryCalculator.nowIsoEat(),
                                cartonsBought = c,
                                loosePiecesBought = l,
                                piecesPerCartonSnapshot = target.item.piecesPerCarton,
                                totalPaidBirr = paid,
                                supplierNote = note.trim()
                            )
                        )
                        restockTarget = null
                    }
                ) { Text("Save Restock") }
            },
            dismissButton = {
                TextButton(onClick = { restockTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Add New Item Dialog (Owner PIN protected)
    if (showNewItemDialog) {
        var sku by remember { mutableStateOf("SKU-${itemsWithStock.size + 1}") }
        var name by remember { mutableStateOf("") }
        var ppc by remember { mutableStateOf("12") }
        var sellPrice by remember { mutableStateOf("") }
        var openStock by remember { mutableStateOf("0") }
        var openCost by remember { mutableStateOf("0") }

        AlertDialog(
            onDismissRequest = { showNewItemDialog = false },
            title = { Text("Add New Product") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU Code") }, singleLine = true)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = ppc, onValueChange = { ppc = it.filter { c -> c.isDigit() } }, label = { Text("Pcs/Carton") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(value = sellPrice, onValueChange = { sellPrice = it }, label = { Text("Sell Price") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = openStock, onValueChange = { openStock = it.filter { c -> c.isDigit() } }, label = { Text("Opening Pcs") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(value = openCost, onValueChange = { openCost = it }, label = { Text("Unit Cost") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank() && (sellPrice.toDoubleOrNull() ?: 0.0) > 0,
                    onClick = {
                        onAddNewItem(
                            ItemEntity(
                                sku = sku.trim(),
                                name = name.trim(),
                                piecesPerCarton = (ppc.toIntOrNull() ?: 1).coerceAtLeast(1),
                                normalSellPriceBirr = sellPrice.toDoubleOrNull() ?: 0.0,
                                openingStockPieces = openStock.toIntOrNull() ?: 0,
                                openingCostPerPieceBirr = openCost.toDoubleOrNull() ?: 0.0
                            )
                        )
                        showNewItemDialog = false
                    }
                ) { Text("Save Item") }
            },
            dismissButton = {
                TextButton(onClick = { showNewItemDialog = false }) { Text("Cancel") }
            }
        )
    }
}

// --- 3. GROSS PROFIT, Z-REPORT & BLIND SPOT-CHECK SCREEN ---
@Composable
fun ReportsScreen(
    sales: List<SaleEntity>,
    itemsWithStock: List<ItemWithStock>,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onDeleteSale: (String) -> Unit
) {
    val todayPrefix = remember { InventoryCalculator.todayDateEat() }
    var filterTodayOnly by remember { mutableStateOf(true) }
    var countedCashInput by remember { mutableStateOf("") }
    var revealBlindCount by remember { mutableStateOf(false) }

    val filteredSales = remember(sales, filterTodayOnly, todayPrefix) {
        sales.filter { !it.isDeleted && (!filterTodayOnly || it.dateIso.startsWith(todayPrefix)) }
    }

    val totalRevenue = filteredSales.sumOf { it.totalRevenueBirr }
    val totalGrossProfit = filteredSales.sumOf { it.grossProfitBirr }
    val totalCogs = totalRevenue - totalGrossProfit
    val totalDiscounts = filteredSales.sumOf { it.discountTotalBirr }

    val cashSales = filteredSales.filter { it.paymentMethod == "Cash" }.sumOf { it.totalRevenueBirr }
    val telebirrSales = filteredSales.filter { it.paymentMethod == "Telebirr" }.sumOf { it.totalRevenueBirr }
    val creditSales = filteredSales.filter { it.paymentMethod == "Credit" }.sumOf { it.totalRevenueBirr }

    val countedCash = countedCashInput.toDoubleOrNull()
    val variance = if (countedCash != null) countedCash - cashSales else null

    val spotCheckItems = remember(itemsWithStock, todayPrefix) {
        itemsWithStock
            .sortedWith(
                compareByDescending<ItemWithStock> { it.isNegativeStock }
                    .thenByDescending { it.isLowStock }
                    .thenByDescending { it.item.normalSellPriceBirr }
            )
            .take(3)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterTodayOnly,
                    onClick = { filterTodayOnly = true },
                    label = { Text("Today ($todayPrefix)") }
                )
                FilterChip(
                    selected = !filterTodayOnly,
                    onClick = { filterTodayOnly = false },
                    label = { Text("All Time") }
                )
            }
        }

        // Hero Gross Profit Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("GROSS PROFIT", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = formatBirr(totalGrossProfit),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Total Sales", style = MaterialTheme.typography.labelSmall)
                            Text(formatBirr(totalRevenue), fontWeight = FontWeight.Bold, color = EmeraldGreen)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Cost of Goods", style = MaterialTheme.typography.labelSmall)
                            Text(formatBirr(totalCogs), fontWeight = FontWeight.Bold)
                        }
                    }
                    if (totalDiscounts > 0.0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Discounts given: ${formatBirr(totalDiscounts)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = AmberWarning
                        )
                    }
                }
            }
        }

        // End-of-Day Z-Report Cash Drawer Reconciliation
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Z-Report Drawer Reconciliation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Expected Cash", style = MaterialTheme.typography.labelSmall)
                            Text(formatBirr(cashSales), fontWeight = FontWeight.Bold, color = EmeraldGreen)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Telebirr", style = MaterialTheme.typography.labelSmall)
                            Text(formatBirr(telebirrSales), fontWeight = FontWeight.Bold, color = DeepTeal)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Credit (Dube)", style = MaterialTheme.typography.labelSmall)
                            Text(formatBirr(creditSales), fontWeight = FontWeight.Bold, color = AmberWarning)
                        }
                    }
                    OutlinedTextField(
                        value = countedCashInput,
                        onValueChange = { countedCashInput = it },
                        label = { Text("Actual Counted Cash in Drawer (ETB)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (variance != null) {
                        val vColor = if (variance == 0.0) EmeraldGreen else if (variance > 0) DeepTeal else AlertRed
                        Text(
                            text = "Cash Variance: ${if (variance > 0) "+" else ""}${formatBirr(variance)}",
                            fontWeight = FontWeight.Bold,
                            color = vColor
                        )
                    }
                }
            }
        }

        // Blind 3-Item Daily Spot-Check Card
        if (spotCheckItems.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Evening Blind Spot-Check (3)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { revealBlindCount = !revealBlindCount }) {
                                Text(if (revealBlindCount) "Hide" else "Reveal Counts")
                            }
                        }
                        Text(
                            text = "Count these 3 items on the shelf BEFORE revealing system numbers.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        spotCheckItems.forEach { sItem ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("• ${sItem.item.name}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (revealBlindCount) "${sItem.currentStockPieces} pcs" else "???",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (revealBlindCount && sItem.isNegativeStock) AlertRed else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Recent Sales (${filteredSales.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        items(filteredSales, key = { it.id }) { sale ->
            val itemName = itemsWithStock.find { it.item.id == sale.itemId }?.item?.name ?: "Item"
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("$itemName × ${sale.piecesSold} pcs", fontWeight = FontWeight.Bold)
                        Text(
                            text = "${formatBirr(sale.totalRevenueBirr)} • ${sale.paymentMethod} • ${sale.soldBy}",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldGreen
                        )
                        if (sale.isDiscounted) {
                            Text(
                                text = "DISCOUNTED: ${formatBirr(sale.soldPricePerPieceBirr)} (Normal ${formatBirr(sale.normalPriceSnapshotBirr)})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = AmberWarning
                            )
                        }
                        if (sale.note.isNotBlank()) {
                            Text(
                                text = "Note: ${sale.note}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(sale.dateIso.take(16).replace("T", " "), style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = {
                        if (isOwnerUnlocked) onDeleteSale(sale.id) else onRequestOwnerUnlock()
                    }) {
                        Icon(
                            imageVector = if (isOwnerUnlocked) Icons.Default.Delete else Icons.Default.Lock,
                            contentDescription = "Void Sale",
                            tint = AlertRed
                        )
                    }
                }
            }
        }
    }
}

// --- 4. SYNC & OWNER SECURITY SCREEN ---
@Composable
fun SyncSettingsScreen(
    pendingCount: Int,
    lastSyncTime: String,
    webAppUrl: String,
    isDefaultPin: Boolean,
    isOwnerUnlocked: Boolean,
    isSyncing: Boolean,
    statusMessage: String?,
    onSaveUrl: (String) -> Unit,
    onChangePin: (String) -> Unit,
    onTriggerSync: () -> Unit,
    onToggleOwnerLock: () -> Unit
) {
    var urlInput by remember(webAppUrl) { mutableStateOf(webAppUrl) }
    var newPinInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isDefaultPin) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AmberWarning.copy(alpha = 0.15f)),
                    border = BorderStroke(1.dp, AmberWarning)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = AmberWarning)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Security Notice: Default Owner PIN (1234) is active. Change it below before handing the phone to helpers.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Google Sheets Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Pending offline records: $pendingCount", fontWeight = FontWeight.SemiBold, color = if (pendingCount > 0) AmberWarning else EmeraldGreen)
                    Text("Last successful sync: $lastSyncTime", style = MaterialTheme.typography.bodySmall)

                    Button(
                        onClick = onTriggerSync,
                        enabled = !isSyncing,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Syncing to Google Sheets...")
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sync Now ($pendingCount Pending)", fontWeight = FontWeight.Bold)
                        }
                    }

                    statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Apps Script Web App URL", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("https://script.google.com/macros/s/.../exec") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = { onSaveUrl(urlInput) }) {
                        Text("Save URL")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Owner Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = onToggleOwnerLock) {
                            Icon(if (isOwnerUnlocked) Icons.Default.LockOpen else Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isOwnerUnlocked) "Lock Now" else "Unlock Owner")
                        }
                    }

                    if (isOwnerUnlocked) {
                        OutlinedTextField(
                            value = newPinInput,
                            onValueChange = { if (it.length <= 6) newPinInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Set New 4-6 Digit Owner PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = newPinInput.length >= 4,
                            onClick = {
                                onChangePin(newPinInput)
                                newPinInput = ""
                            }
                        ) { Text("Update Owner PIN") }
                    }
                }
            }
        }
    }
}
