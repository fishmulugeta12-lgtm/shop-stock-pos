@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.shopstock.pos.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.shopstock.pos.data.ImageStorageHelper
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import com.shopstock.pos.data.InventoryCalculator
import com.shopstock.pos.data.ItemEntity
import com.shopstock.pos.data.ItemWithStock
import com.shopstock.pos.data.PurchaseEntity

@Composable
fun StockScreen(
    itemsWithStock: List<ItemWithStock>,
    purchases: List<PurchaseEntity>,
    allItems: List<ItemEntity>,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onAddPurchase: (PurchaseEntity) -> Unit,
    onVoidPurchase: (purchaseId: String) -> Unit,
    onSaveItem: (ItemEntity) -> Unit,
    onDeleteItem: (itemId: String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) } // 0 all, 1 running low, 2 out
    var detailId by remember { mutableStateOf<String?>(null) }
    var restockId by remember { mutableStateOf<String?>(null) }
    var editPurchase by remember { mutableStateOf<PurchaseEntity?>(null) }
    var editId by remember { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }

    val lowCount = itemsWithStock.count { it.level() != StockLevel.OK }
    val outCount = itemsWithStock.count { it.level() == StockLevel.OUT }

    val shown = remember(itemsWithStock, query, filter) {
        itemsWithStock.filter { s ->
            (query.isBlank() ||
                    s.item.name.contains(query.trim(), ignoreCase = true) ||
                    s.item.sku.contains(query.trim(), ignoreCase = true)) &&
                    when (filter) {
                        1 -> s.level() != StockLevel.OK
                        2 -> s.level() == StockLevel.OUT
                        else -> true
                    }
        }
    }

    fun byId(id: String?): ItemWithStock? = itemsWithStock.firstOrNull { it.item.id == id }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                placeholder = { Text("Search product…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, contentDescription = "Clear search") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text("All (${itemsWithStock.size})") })
                FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text("Running low ($lowCount)") })
                FilterChip(selected = filter == 2, onClick = { filter = 2 }, label = { Text("Out ($outCount)") })
            }
            Spacer(Modifier.height(8.dp))

            if (shown.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.Inventory2,
                    title = if (filter == 0 && query.isBlank()) "No products yet" else "Nothing here",
                    hint = if (filter == 0 && query.isBlank()) "Tap \"New product\" to add one." else "Good news – nothing matches this filter."
                )
            }

            LazyColumn(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                items(shown, key = { it.item.id }) { s ->
                    val level = s.level()
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { detailId = s.item.id },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val rowThumb = remember(s.item.imagePath) {
                                ImageStorageHelper.loadBitmap(s.item.imagePath)
                            }
                            if (rowThumb != null) {
                                Image(
                                    bitmap = rowThumb.asImageBitmap(),
                                    contentDescription = s.item.name,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(s.item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Sells at ${formatBirr(s.item.normalSellPriceBirr)}  ·  1 carton = ${s.item.piecesPerCarton} pcs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                StatusPill(level.label, level.color)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "${s.currentStockPieces}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = level.color
                                )
                                Text("pieces", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FilledTonalButton(
                                    onClick = { if (isOwnerUnlocked) restockId = s.item.id else onRequestOwnerUnlock() },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        if (isOwnerUnlocked) Icons.Default.Add else Icons.Default.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add stock")
                                }
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { if (isOwnerUnlocked) showNew = true else onRequestOwnerUnlock() },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            icon = { Icon(if (isOwnerUnlocked) Icons.Default.Add else Icons.Default.Lock, contentDescription = null) },
            text = { Text("New product", fontWeight = FontWeight.Bold) }
        )
    }

    // ---------- Product details ----------
    byId(detailId)?.let { s ->
        val history = purchases.filter { it.itemId == s.item.id && !it.isDeleted }.take(5)
        AlertDialog(
            onDismissRequest = { detailId = null },
            title = { Text(s.item.name) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailRow("In stock", "${s.currentStockPieces} pcs")
                    DetailRow("Selling price", formatBirr(s.item.normalSellPriceBirr))
                    DetailRow("Average cost", if (isOwnerUnlocked) formatBirr(s.weightedAvgCostBirr) else "Owner only")
                    DetailRow("Warn me at", "${s.item.minStockLevel} pcs or less")
                    DetailRow("One carton", "${s.item.piecesPerCarton} pcs")

                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { if (isOwnerUnlocked) { editId = s.item.id; detailId = null } else onRequestOwnerUnlock() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(if (isOwnerUnlocked) Icons.Default.Edit else Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Change price or details")
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("Recent restocks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (history.isEmpty()) {
                        Text("No restocks recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    history.forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("+${p.totalPiecesAdded} pcs · paid ${formatBirr(p.totalPaidBirr)}", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    p.dateIso.take(10) + if (p.supplierNote.isNotBlank()) " · ${p.supplierNote}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(onClick = { if (isOwnerUnlocked) editPurchase = p else onRequestOwnerUnlock() }) {
                                    Icon(
                                        if (isOwnerUnlocked) Icons.Default.Edit else Icons.Default.Lock,
                                        contentDescription = "Edit this restock",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { if (isOwnerUnlocked) onVoidPurchase(p.id) else onRequestOwnerUnlock() }) {
                                    Icon(
                                        if (isOwnerUnlocked) Icons.Default.Delete else Icons.Default.Lock,
                                        contentDescription = "Remove this restock",
                                        tint = AlertRed
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { if (isOwnerUnlocked) { restockId = s.item.id; detailId = null } else onRequestOwnerUnlock() }) {
                    Text("Add stock")
                }
            },
            dismissButton = { TextButton(onClick = { detailId = null }) { Text("Close") } }
        )
    }

    // ---------- Add stock ----------
    byId(restockId)?.let { target ->
        var cartons by remember(target.item.id) { mutableStateOf("1") }
        var loosePieces by remember(target.item.id) { mutableStateOf("0") }
        var totalPaid by remember(target.item.id) { mutableStateOf("") }
        var note by remember(target.item.id) { mutableStateOf("") }

        val c = cartons.toIntOrNull() ?: 0
        val l = loosePieces.toIntOrNull() ?: 0
        val totalAdded = (c * target.item.piecesPerCarton) + l
        val paid = totalPaid.toDoubleOrNull() ?: 0.0

        AlertDialog(
            onDismissRequest = { restockId = null },
            title = { Text("Add stock: ${target.item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("1 carton = ${target.item.piecesPerCarton} pieces", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cartons,
                            onValueChange = { cartons = it.filter { ch -> ch.isDigit() }.take(5) },
                            label = { Text("Cartons") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = loosePieces,
                            onValueChange = { loosePieces = it.filter { ch -> ch.isDigit() }.take(5) },
                            label = { Text("Extra pieces") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = totalPaid,
                        onValueChange = { totalPaid = cleanDecimal(it).take(12) },
                        label = { Text("Total you paid (ETB)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Supplier (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (totalAdded > 0 && paid > 0) {
                        Text(
                            "Adding $totalAdded pieces at ${formatBirr(paid / totalAdded)} each",
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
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
                        restockId = null
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { restockId = null }) { Text("Cancel") } }
        )
    }


    // ---------- Edit existing restock ----------
    editPurchase?.let { existing ->
        var cartons by remember(existing.id) { mutableStateOf(existing.cartonsBought.toString()) }
        var loosePieces by remember(existing.id) { mutableStateOf(existing.loosePiecesBought.toString()) }
        var totalPaid by remember(existing.id) { mutableStateOf(numberText(existing.totalPaidBirr)) }
        var note by remember(existing.id) { mutableStateOf(existing.supplierNote) }

        val c = cartons.toIntOrNull() ?: 0
        val l = loosePieces.toIntOrNull() ?: 0
        val totalAdded = (c * existing.piecesPerCartonSnapshot) + l
        val paid = totalPaid.toDoubleOrNull() ?: 0.0

        AlertDialog(
            onDismissRequest = { editPurchase = null },
            title = { Text("Edit restock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("1 carton = ${existing.piecesPerCartonSnapshot} pieces", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cartons,
                            onValueChange = { cartons = it.filter { ch -> ch.isDigit() }.take(5) },
                            label = { Text("Cartons") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = loosePieces,
                            onValueChange = { loosePieces = it.filter { ch -> ch.isDigit() }.take(5) },
                            label = { Text("Extra pieces") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = totalPaid,
                        onValueChange = { totalPaid = cleanDecimal(it).take(12) },
                        label = { Text("Total you paid (ETB)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Supplier (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (totalAdded > 0 && paid > 0) {
                        Text(
                            "Updated: $totalAdded pieces at ${formatBirr(paid / totalAdded)} each",
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = totalAdded > 0 && paid > 0,
                    onClick = {
                        onAddPurchase(
                            existing.copy(
                                cartonsBought = c,
                                loosePiecesBought = l,
                                totalPaidBirr = paid,
                                supplierNote = note.trim(),
                                updatedAt = System.currentTimeMillis(),
                                syncStatus = com.shopstock.pos.data.SyncStatus.PENDING.name
                            )
                        )
                        editPurchase = null
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editPurchase = null }) { Text("Cancel") } }
        )
    }

    // ---------- New product ----------
    if (showNew) {
        ProductDialog(
            existing = null,
            nextSku = InventoryCalculator.nextSku(allItems),
            onSave = { onSaveItem(it); showNew = false },
            onDelete = null,
            onDismiss = { showNew = false }
        )
    }

    // ---------- Edit product ----------
    byId(editId)?.let { target ->
        ProductDialog(
            existing = target.item,
            nextSku = target.item.sku,
            onSave = { onSaveItem(it); editId = null },
            onDelete = { onDeleteItem(target.item.id); editId = null },
            onDismiss = { editId = null }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ProductDialog(
    existing: ItemEntity?,
    nextSku: String,
    onSave: (ItemEntity) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sellPrice by remember { mutableStateOf(existing?.let { numberText(it.normalSellPriceBirr) } ?: "") }
    var ppc by remember { mutableStateOf((existing?.piecesPerCarton ?: 12).toString()) }
    var minStock by remember { mutableStateOf((existing?.minStockLevel ?: 5).toString()) }
    var openStock by remember { mutableStateOf("0") }
    var openCost by remember { mutableStateOf("") }
    var imagePath by remember { mutableStateOf(existing?.imagePath ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val newPath = ImageStorageHelper.saveBitmap(context, bitmap, existing?.id ?: nextSku)
            if (imagePath.isNotBlank() && imagePath != existing?.imagePath) {
                ImageStorageHelper.deleteFile(imagePath)
            }
            imagePath = newPath
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val newPath = ImageStorageHelper.saveUri(context, uri, existing?.id ?: nextSku)
            if (newPath != null) {
                if (imagePath.isNotBlank() && imagePath != existing?.imagePath) {
                    ImageStorageHelper.deleteFile(imagePath)
                }
                imagePath = newPath
            }
        }
    }

    val price = sellPrice.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New product" else "Change product") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                // Optional product photo (saved locally on phone only)
                val previewBitmap = remember(imagePath) { ImageStorageHelper.loadBitmap(imagePath) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "Product photo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                Icons.Default.PhotoCamera,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { cameraLauncher.launch(null) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(if (previewBitmap == null) "Take photo" else "Retake")
                            }
                            OutlinedButton(
                                onClick = { galleryLauncher.launch("image/*") },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Gallery")
                            }
                        }
                        if (previewBitmap != null) {
                            TextButton(
                                onClick = {
                                    if (imagePath != existing?.imagePath) {
                                        ImageStorageHelper.deleteFile(imagePath)
                                    }
                                    imagePath = ""
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("Remove photo", color = AlertRed, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Product name") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sellPrice, onValueChange = { sellPrice = cleanDecimal(it).take(12) },
                    label = { Text("Selling price (ETB)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ppc, onValueChange = { ppc = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Pieces per carton") }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = minStock, onValueChange = { minStock = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Warn me at") }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                if (existing == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = openStock, onValueChange = { openStock = it.filter { c -> c.isDigit() }.take(6) },
                            label = { Text("Pieces in stock now") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = openCost, onValueChange = { openCost = cleanDecimal(it).take(12) },
                            label = { Text("Cost of 1 piece") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    Text(
                        "\"Cost of 1 piece\" is what you paid for it. It is used to work out your profit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "A new price only applies to future sales. Past sales keep the price they were sold at.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = AlertRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remove this product", color = AlertRed)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && price > 0.0,
                onClick = {
                    if (existing != null && existing.imagePath.isNotBlank() && existing.imagePath != imagePath) {
                        ImageStorageHelper.deleteFile(existing.imagePath)
                    }
                    val perCarton = (ppc.toIntOrNull() ?: 1).coerceAtLeast(1)
                    val warnAt = minStock.toIntOrNull() ?: 0
                    if (existing == null) {
                        onSave(
                            ItemEntity(
                                sku = nextSku,
                                name = name.trim(),
                                piecesPerCarton = perCarton,
                                normalSellPriceBirr = price,
                                minStockLevel = warnAt,
                                openingStockPieces = openStock.toIntOrNull() ?: 0,
                                openingCostPerPieceBirr = openCost.toDoubleOrNull() ?: 0.0,
                                imagePath = imagePath
                            )
                        )
                    } else {
                        onSave(
                            existing.copy(
                                name = name.trim(),
                                piecesPerCarton = perCarton,
                                normalSellPriceBirr = price,
                                minStockLevel = warnAt,
                                imagePath = imagePath,
                                updatedAt = System.currentTimeMillis(),
                                syncStatus = com.shopstock.pos.data.SyncStatus.PENDING.name
                            )
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (confirmDelete && existing != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove ${existing.name}?") },
            text = { Text("It will disappear from Sell and Stock. Past sales stay in your reports.") },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; onDelete() },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep it") } }
        )
    }
}
