package com.shopstock.pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.shopstock.pos.data.ItemWithStock
import com.shopstock.pos.data.PreferencesManager
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.floor
import kotlin.math.round

/** 1,200 ETB  or  138.50 ETB  (cents only shown when there are any). */
fun formatBirr(amount: Double): String {
    val rounded = round(amount * 100.0) / 100.0
    return if (rounded == floor(rounded)) {
        String.format(Locale.US, "%,.0f ETB", rounded)
    } else {
        String.format(Locale.US, "%,.2f ETB", rounded)
    }
}

/** 180 or 138.5 – for filling text boxes. */
fun numberText(value: Double): String {
    val rounded = round(value * 100.0) / 100.0
    return if (rounded == floor(rounded)) rounded.toLong().toString()
    else String.format(Locale.US, "%.2f", rounded)
}

/** Keeps only digits and one decimal point. */
fun cleanDecimal(input: String): String {
    var seenDot = false
    return input.filter { ch ->
        when {
            ch.isDigit() -> true
            ch == '.' && !seenDot -> { seenDot = true; true }
            else -> false
        }
    }
}

enum class StockLevel(val label: String, val color: Color) {
    OUT("Out of stock", AlertRed),
    LOW("Running low", AmberWarning),
    OK("In stock", EmeraldGreen)
}

fun ItemWithStock.level(): StockLevel = when {
    currentStockPieces <= 0 -> StockLevel.OUT
    isLowStock -> StockLevel.LOW
    else -> StockLevel.OK
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
}

@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Owner PIN: creates the PIN the first time, afterwards asks for it.
 * Five wrong tries block the pad for one minute.
 */
@Composable
fun OwnerPinDialog(
    prefs: PreferencesManager,
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    val creating = remember { !prefs.hasOwnerPin() }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var blockedSeconds by remember { mutableStateOf(prefs.lockoutSecondsLeft()) }

    LaunchedEffect(blockedSeconds) {
        if (blockedSeconds > 0) {
            delay(1000)
            blockedSeconds = prefs.lockoutSecondsLeft()
        }
    }

    fun submit() {
        if (creating) {
            when {
                pin.length < 4 -> error = "Use at least 4 digits."
                pin != confirm -> error = "The two PINs are not the same."
                else -> { prefs.setOwnerPin(pin); onUnlocked() }
            }
        } else {
            if (prefs.checkOwnerPin(pin)) {
                onUnlocked()
            } else {
                pin = ""
                blockedSeconds = prefs.lockoutSecondsLeft()
                error = if (blockedSeconds > 0) null else "Wrong PIN. Try again."
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (creating) "Create your owner PIN" else "Owner PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (creating) {
                    Text(
                        "This PIN protects profit, prices, restocking and removing sales. Choose 4 to 6 digits and do not tell your helpers.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (it.length <= 6) pin = it.filter { ch -> ch.isDigit() }
                        error = null
                    },
                    label = { Text(if (creating) "New PIN" else "Enter PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    enabled = blockedSeconds == 0
                )
                if (creating) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = {
                            if (it.length <= 6) confirm = it.filter { ch -> ch.isDigit() }
                            error = null
                        },
                        label = { Text("Type it again") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                }
                if (blockedSeconds > 0) {
                    Text(
                        "Too many wrong tries. Wait $blockedSeconds seconds.",
                        color = AlertRed,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                error?.let { Text(it, color = AlertRed, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = {
            Button(
                onClick = { submit() },
                enabled = blockedSeconds == 0 && pin.isNotEmpty()
            ) { Text(if (creating) "Save PIN" else "Unlock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
