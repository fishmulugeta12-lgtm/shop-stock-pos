@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.shopstock.pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shopstock.pos.data.InventoryCalculator
import com.shopstock.pos.data.PaymentMethod
import com.shopstock.pos.data.SaleEntity
import kotlin.math.abs

private val PERIODS = listOf("Today", "7 days", "This month", "All time")

/** "2026-12-20T15:44:10+03:00" -> "20/12  15:44" */
private fun dateLabel(dateIso: String): String =
    if (dateIso.length >= 16) "${dateIso.substring(8, 10)}/${dateIso.substring(5, 7)}  ${dateIso.substring(11, 16)}" else dateIso

@Composable
fun MoneyScreen(
    sales: List<SaleEntity>,
    itemNames: Map<String, String>,
    today: String,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onVoidSale: (groupId: String) -> Unit
) {
    var period by rememberSaveable { mutableStateOf(0) }
    var countedCash by rememberSaveable { mutableStateOf("") }
    var voidTarget by remember { mutableStateOf<String?>(null) }

    val startDate = when (period) {
        0 -> today
        1 -> InventoryCalculator.dateMinusDays(today, 6)
        2 -> InventoryCalculator.monthStart(today)
        else -> ""
    }

    val active = remember(sales, startDate) {
        sales.filter { !it.isDeleted && it.dateIso.take(10) >= startDate }
    }
    val receipts = remember(active) {
        active.groupBy { it.groupKey }.values.sortedByDescending { g -> g.maxOf { it.dateIso } }
    }

    val revenue = active.sumOf { it.totalRevenueBirr }
    val profit = active.sumOf { it.grossProfitBirr }
    val discounts = active.sumOf { it.discountBirr }
    val byPayment = PaymentMethod.values().associateWith { m ->
        active.filter { PaymentMethod.fromName(it.paymentMethod) == m }.sumOf { it.totalRevenueBirr }
    }
    val bestSellers = remember(active) {
        active.groupBy { it.itemId }
            .map { (id, list) -> Triple(itemNames[id] ?: "Removed product", list.sumOf { it.piecesSold }, list.sumOf { it.totalRevenueBirr }) }
            .sortedByDescending { it.second }
            .take(5)
    }

    val expectedCash = byPayment[PaymentMethod.CASH] ?: 0.0
    val counted = countedCash.toDoubleOrNull()
    val difference = counted?.let { it - expectedCash }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PERIODS.forEachIndexed { index, label ->
                    FilterChip(selected = period == index, onClick = { period = index }, label = { Text(label) })
                }
            }
        }

        // Sales + profit
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("MONEY IN (SALES)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(
                        formatBirr(revenue),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text("${receipts.size} sales", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isOwnerUnlocked) {
                        Text("PROFIT", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(
                            formatBirr(profit),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (profit >= 0) EmeraldGreen else AlertRed
                        )
                        if (revenue > 0) {
                            Text("${(profit / revenue * 100).toInt()}% of sales", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (discounts > 0.5) {
                            Text("Discounts given: ${formatBirr(discounts)}", style = MaterialTheme.typography.bodyMedium, color = AmberWarning)
                        }
                        Text(
                            "Profit = sales minus what the goods cost you. Rent, electricity, salaries and transport are not included.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("PROFIT", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text("Only the owner can see this.", style = MaterialTheme.typography.bodyMedium)
                            }
                            OutlinedButton(onClick = onRequestOwnerUnlock) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Unlock")
                            }
                        }
                    }
                }
            }
        }

        // How people paid
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionTitle("How customers paid")
                    PaymentMethod.values().forEach { m ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(m.label, style = MaterialTheme.typography.bodyLarge)
                            Text(formatBirr(byPayment[m] ?: 0.0), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Cash drawer check (today only)
        if (period == 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("End-of-day cash check")
                        Text(
                            "Cash sales today: ${formatBirr(expectedCash)}. Count the drawer and type the total below.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = countedCash,
                            onValueChange = { countedCash = cleanDecimal(it).take(12) },
                            label = { Text("Cash I counted (ETB)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (difference != null) {
                            when {
                                abs(difference) < 0.5 -> Text("Perfect – the cash matches.", color = EmeraldGreen, fontWeight = FontWeight.Bold)
                                difference < 0 -> Text("Short by ${formatBirr(-difference)}", color = AlertRed, fontWeight = FontWeight.Bold)
                                else -> Text("Extra ${formatBirr(difference)} in the drawer", color = AmberWarning, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (bestSellers.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle("Best sellers")
                        bestSellers.forEachIndexed { i, (name, pcs, money) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${i + 1}. $name", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                Text("$pcs pcs · ${formatBirr(money)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        item { SectionTitle("Sales list") }

        if (receipts.isEmpty()) {
            item {
                EmptyState(Icons.Default.Receipt, "No sales yet", "Sales you make will show up here.")
            }
        }

        items(receipts.take(100), key = { it.first().groupKey }) { group ->
            val groupKey = group.first().groupKey
            val total = group.sumOf { it.totalRevenueBirr }
            val groupProfit = group.sumOf { it.grossProfitBirr }
            val method = PaymentMethod.fromName(group.first().paymentMethod)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(dateLabel(group.first().dateIso), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        group.forEach { line ->
                            Text(
                                "${itemNames[line.itemId] ?: "Removed product"} × ${line.piecesSold}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            "${method.label} · by ${group.first().soldBy}" +
                                    if (isOwnerUnlocked) " · profit ${formatBirr(groupProfit)}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(formatBirr(total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = EmeraldGreen)
                        IconButton(onClick = { if (isOwnerUnlocked) voidTarget = groupKey else onRequestOwnerUnlock() }) {
                            Icon(
                                if (isOwnerUnlocked) Icons.Default.Delete else Icons.Default.Lock,
                                contentDescription = "Remove this sale",
                                tint = AlertRed
                            )
                        }
                    }
                }
            }
        }

        if (receipts.size > 100) {
            item {
                Text(
                    "Showing the latest 100 sales. Totals above include all of them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    voidTarget?.let { groupId ->
        AlertDialog(
            onDismissRequest = { voidTarget = null },
            title = { Text("Remove this sale?") },
            text = { Text("The sale is taken out of your totals and the items go back into stock.") },
            confirmButton = {
                Button(
                    onClick = { onVoidSale(groupId); voidTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) { Text("Remove sale") }
            },
            dismissButton = { TextButton(onClick = { voidTarget = null }) { Text("Keep it") } }
        )
    }
}
