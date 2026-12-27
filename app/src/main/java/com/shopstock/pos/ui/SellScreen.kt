@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.shopstock.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.shopstock.pos.data.ImageStorageHelper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shopstock.pos.data.ItemWithStock
import com.shopstock.pos.data.PaymentMethod

/** One product line of the sale being completed. */
data class SaleLine(val stockItem: ItemWithStock, val qty: Int, val price: Double)

@Composable
fun SellScreen(
    itemsWithStock: List<ItemWithStock>,
    cart: Map<String, Int>,
    staffNames: List<String>,
    lastStaff: String,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onUpdateCart: (itemId: String, newQty: Int) -> Unit,
    onClearCart: () -> Unit,
    onReorderItems: (List<com.shopstock.pos.data.ItemEntity>) -> Unit,
    onCompleteSale: (lines: List<SaleLine>, payment: PaymentMethod, soldBy: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var qtyEditItem by remember { mutableStateOf<ItemWithStock?>(null) }
    var showCheckout by remember { mutableStateOf(false) }
    var showReorder by remember { mutableStateOf(false) }

    val filteredItems = remember(itemsWithStock, searchQuery) {
        if (searchQuery.isBlank()) itemsWithStock
        else itemsWithStock.filter {
            it.item.name.contains(searchQuery.trim(), ignoreCase = true) ||
                    it.item.sku.contains(searchQuery.trim(), ignoreCase = true)
        }
    }

    val cartLines = remember(cart, itemsWithStock) {
        itemsWithStock
            .filter { (cart[it.item.id] ?: 0) > 0 }
            .map { SaleLine(it, cart.getValue(it.item.id), it.item.normalSellPriceBirr) }
    }
    val totalPieces = cartLines.sumOf { it.qty }
    val totalBirr = cartLines.sumOf { it.qty * it.price }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.weight(1f),
            placeholder = { Text("Search product…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        FilledTonalIconButton(
            onClick = { if (isOwnerUnlocked) showReorder = true else onRequestOwnerUnlock() },
            modifier = Modifier.size(52.dp)
        ) {
            Icon(Icons.Default.SwapVert, contentDescription = "Reorder products")
        }
        }

        if (filteredItems.isEmpty()) {
            EmptyState(
                icon = Icons.Default.Search,
                title = if (itemsWithStock.isEmpty()) "No products yet" else "Nothing found",
                hint = if (itemsWithStock.isEmpty()) "Go to the Stock tab to add your first product." else "Try a different name."
            )
        }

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
                ProductTile(
                    stockItem = stockItem,
                    qtyInCart = cart[stockItem.item.id] ?: 0,
                    onChange = { onUpdateCart(stockItem.item.id, it) },
                    onTypeQty = { qtyEditItem = stockItem }
                )
            }
        }

        if (totalPieces > 0) {
            Surface(tonalElevation = 8.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onClearCart) { Text("Clear") }
                    Button(
                        onClick = { showCheckout = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.ShoppingCart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Review sale · ${formatBirr(totalBirr)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    qtyEditItem?.let { target ->
        var qtyInput by remember(target.item.id) { mutableStateOf((cart[target.item.id] ?: 1).toString()) }
        AlertDialog(
            onDismissRequest = { qtyEditItem = null },
            title = { Text(target.item.name) },
            text = {
                OutlinedTextField(
                    value = qtyInput,
                    onValueChange = { qtyInput = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("How many pieces?") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateCart(target.item.id, qtyInput.toIntOrNull() ?: 0)
                    qtyEditItem = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { qtyEditItem = null }) { Text("Cancel") } }
        )
    }


    if (showReorder) {
        ReorderItemsDialog(
            items = itemsWithStock.map { it.item },
            onDismiss = { showReorder = false },
            onSaveOrder = { ordered ->
                showReorder = false
                onReorderItems(ordered)
            }
        )
    }

    if (showCheckout && cartLines.isNotEmpty()) {
        CheckoutDialog(
            lines = cartLines,
            staffNames = staffNames,
            lastStaff = lastStaff,
            isOwnerUnlocked = isOwnerUnlocked,
            onRequestOwnerUnlock = onRequestOwnerUnlock,
            onDismiss = { showCheckout = false },
            onConfirm = { lines, payment, soldBy ->
                showCheckout = false
                onCompleteSale(lines, payment, soldBy)
            }
        )
    }
}

@Composable
private fun ProductTile(
    stockItem: ItemWithStock,
    qtyInCart: Int,
    onChange: (Int) -> Unit,
    onTypeQty: () -> Unit
) {
    val level = stockItem.level()
    val left = stockItem.currentStockPieces - qtyInCart

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(qtyInCart + 1) },
        shape = RoundedCornerShape(16.dp),
        border = if (qtyInCart > 0) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val thumb = remember(stockItem.item.imagePath) {
                ImageStorageHelper.loadBitmap(stockItem.item.imagePath)
            }
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = stockItem.item.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = stockItem.item.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatBirr(stockItem.item.normalSellPriceBirr),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (level == StockLevel.OUT && qtyInCart == 0) "Out of stock" else "$left left",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (left <= 0) AlertRed else level.color
            )
            Spacer(Modifier.height(4.dp))

            if (qtyInCart == 0) {
                FilledTonalButton(
                    onClick = { onChange(1) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilledTonalIconButton(onClick = { onChange(qtyInCart - 1) }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Default.Remove, contentDescription = "One less")
                    }
                    Surface(
                        modifier = Modifier.clickable { onTypeQty() },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "$qtyInCart",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    FilledIconButton(onClick = { onChange(qtyInCart + 1) }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "One more")
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckoutDialog(
    lines: List<SaleLine>,
    staffNames: List<String>,
    lastStaff: String,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (List<SaleLine>, PaymentMethod, String) -> Unit
) {
    val priceText = remember {
        mutableStateMapOf<String, String>().apply {
            lines.forEach { put(it.stockItem.item.id, numberText(it.price)) }
        }
    }
    var payment by remember { mutableStateOf(PaymentMethod.CASH) }
    var staff by remember {
        mutableStateOf(if (lastStaff in staffNames) lastStaff else staffNames.first())
    }

    val finalLines = lines.map {
        it.copy(price = priceText[it.stockItem.item.id]?.toDoubleOrNull() ?: 0.0)
    }
    val allPricesValid = finalLines.all { it.price > 0.0 }
    val total = finalLines.sumOf { it.qty * it.price }
    val belowCost = finalLines.any { it.price > 0.0 && it.price < it.stockItem.weightedAvgCostBirr - 0.001 }
    val needsOwner = belowCost && !isOwnerUnlocked

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Confirm sale", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    finalLines.forEach { line ->
                        val id = line.stockItem.item.id
                        val normal = line.stockItem.item.normalSellPriceBirr
                        val cost = line.stockItem.weightedAvgCostBirr
                        val stock = line.stockItem.currentStockPieces

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${line.stockItem.item.name}  ×  ${line.qty}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                OutlinedTextField(
                                    value = priceText[id] ?: "",
                                    onValueChange = { priceText[id] = cleanDecimal(it).take(10) },
                                    label = { Text("Price each (ETB)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.width(170.dp),
                                    isError = line.price <= 0.0
                                )
                                Text(
                                    formatBirr(line.qty * line.price),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (line.qty > stock) {
                                Text(
                                    if (stock <= 0) "None in stock – check your count." else "Only $stock in stock – check your count.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberWarning
                                )
                            }
                            if (line.price > 0.0 && line.price < cost - 0.001) {
                                Text(
                                    "Below your cost (${formatBirr(cost)}). Owner PIN needed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AlertRed,
                                    fontWeight = FontWeight.Medium
                                )
                            } else if (line.price > 0.0 && line.price < normal - 0.001) {
                                Text(
                                    "Discount of ${formatBirr((normal - line.price) * line.qty)} (normal price ${formatBirr(normal)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberWarning
                                )
                            }
                        }
                    }

                    Text("How did the customer pay?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaymentMethod.values().forEach { method ->
                            FilterChip(
                                selected = payment == method,
                                onClick = { payment = method },
                                label = { Text(method.label) }
                            )
                        }
                    }

                    if (staffNames.size > 1) {
                        Text("Who is selling?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            staffNames.forEach { name ->
                                FilterChip(
                                    selected = staff == name,
                                    onClick = { staff = name },
                                    label = { Text(name) }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total", style = MaterialTheme.typography.titleMedium)
                    Text(
                        formatBirr(total),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldGreen
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) { Text("Back") }
                    Button(
                        enabled = allPricesValid,
                        onClick = {
                            if (needsOwner) onRequestOwnerUnlock() else onConfirm(finalLines, payment, staff)
                        },
                        modifier = Modifier.weight(2f).height(52.dp)
                    ) {
                        Icon(if (needsOwner) Icons.Default.Lock else Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (needsOwner) "Owner PIN needed" else "Complete sale",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReorderItemsDialog(
    items: List<com.shopstock.pos.data.ItemEntity>,
    onDismiss: () -> Unit,
    onSaveOrder: (List<com.shopstock.pos.data.ItemEntity>) -> Unit
) {
    val ordered = remember { mutableStateListOf<com.shopstock.pos.data.ItemEntity>().apply { addAll(items) } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Rearrange products", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Use the arrows to change the order shown on the Sell screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ordered.forEachIndexed { index, item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${index + 1}. ${item.name}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row {
                                    IconButton(
                                        enabled = index > 0,
                                        onClick = {
                                            val tmp = ordered[index - 1]
                                            ordered[index - 1] = ordered[index]
                                            ordered[index] = tmp
                                        }
                                    ) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                                    }
                                    IconButton(
                                        enabled = index < ordered.lastIndex,
                                        onClick = {
                                            val tmp = ordered[index + 1]
                                            ordered[index + 1] = ordered[index]
                                            ordered[index] = tmp
                                        }
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                                    }
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(50.dp)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val now = System.currentTimeMillis()
                            val updated = ordered.mapIndexed { idx, item ->
                                item.copy(
                                    sortOrder = idx,
                                    updatedAt = now,
                                    syncStatus = com.shopstock.pos.data.SyncStatus.PENDING.name
                                )
                            }
                            onSaveOrder(updated)
                        },
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Text("Save order", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
