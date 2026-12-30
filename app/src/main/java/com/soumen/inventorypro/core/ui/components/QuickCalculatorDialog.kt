package com.soumen.inventorypro.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Handy modal popup calculator accessible from the top app bar.
 * Uses BigDecimal for decimal-accurate pricing/quantity math.
 */
@Composable
fun QuickCalculatorDialog(
    onDismiss: () -> Unit
) {
    var display by remember { mutableStateOf("0") }
    var accumulator by remember { mutableStateOf<BigDecimal?>(null) }
    var pendingOp by remember { mutableStateOf<String?>(null) }
    var resetNext by remember { mutableStateOf(false) }

    fun formatBd(bd: BigDecimal): String {
        val stripped = bd.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (stripped.compareTo(BigDecimal.ZERO) == 0) "0" else stripped.toPlainString()
    }

    fun compute(a: BigDecimal, b: BigDecimal, op: String): BigDecimal? = when (op) {
        "+" -> a.add(b)
        "-" -> a.subtract(b)
        "×" -> a.multiply(b)
        "÷" -> if (b.compareTo(BigDecimal.ZERO) == 0) null else a.divide(b, 6, RoundingMode.HALF_UP)
        else -> b
    }

    fun onDigit(d: String) {
        display = if (resetNext || display == "0" || display == "Error") {
            resetNext = false
            if (d == ".") "0." else d
        } else {
            if (d == "." && display.contains(".")) display else display + d
        }
    }

    fun onOperator(op: String) {
        val current = display.toBigDecimalOrNull() ?: return
        val acc = accumulator
        val prevOp = pendingOp
        if (acc != null && prevOp != null && !resetNext) {
            val res = compute(acc, current, prevOp)
            if (res == null) {
                display = "Error"
                accumulator = null
                pendingOp = null
                resetNext = true
                return
            }
            accumulator = res
            display = formatBd(res)
        } else {
            accumulator = current
        }
        pendingOp = op
        resetNext = true
    }

    fun onEquals() {
        val acc = accumulator ?: return
        val op = pendingOp ?: return
        val current = display.toBigDecimalOrNull() ?: return
        val res = compute(acc, current, op)
        display = if (res == null) "Error" else formatBd(res)
        accumulator = null
        pendingOp = null
        resetNext = true
    }

    fun onPercent() {
        val current = display.toBigDecimalOrNull() ?: return
        display = formatBd(current.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP))
        resetNext = true
    }

    ProtectedModalDialog(
        title = "Quick Calculator",
        subtitle = pendingOp?.let { op -> "${accumulator?.let { formatBd(it) }.orEmpty()} $op" },
        onDismiss = onDismiss,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Text(
                    text = display,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }

            val rows = listOf(
                listOf("C", "⌫", "%", "÷"),
                listOf("7", "8", "9", "×"),
                listOf("4", "5", "6", "-"),
                listOf("1", "2", "3", "+"),
                listOf("0", ".", "=")
            )

            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { key ->
                        val weight = if (key == "0") 2f else 1f
                        val isOp = key in listOf("÷", "×", "-", "+")
                        val isEq = key == "="
                        val isUtil = key in listOf("C", "⌫", "%")

                        val handle: () -> Unit = {
                            when (key) {
                                "C" -> {
                                    display = "0"
                                    accumulator = null
                                    pendingOp = null
                                    resetNext = false
                                }
                                "⌫" -> {
                                    display = if (display.length <= 1 || display == "Error") "0" else display.dropLast(1)
                                }
                                "%" -> onPercent()
                                "=" -> onEquals()
                                in listOf("÷", "×", "-", "+") -> onOperator(key)
                                else -> onDigit(key)
                            }
                        }

                        when {
                            isEq -> Button(
                                onClick = handle,
                                modifier = Modifier.weight(weight).height(52.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(key, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            isOp || isUtil -> FilledTonalButton(
                                onClick = handle,
                                modifier = Modifier.weight(weight).height(52.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(key, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            else -> OutlinedButton(
                                onClick = handle,
                                modifier = Modifier.weight(weight).height(52.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(key, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
