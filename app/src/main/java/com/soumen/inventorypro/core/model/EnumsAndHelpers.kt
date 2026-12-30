package com.soumen.inventorypro.core.model

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

@Serializable
enum class WorkspaceMode {
    COMMERCIAL,
    CONSUMPTION
}

@Serializable
enum class CostingMethod {
    FEFO,
    FIFO,
    WEIGHTED_AVG,
    SPECIFIC_ID
}

@Serializable
enum class LedgerType {
    OPENING_STOCK,
    PURCHASE_IN,
    SALE_OUT,
    CONSUMPTION_OUT,
    WASTAGE_OUT,
    PRODUCTION_CONSUME,
    PRODUCTION_OUTPUT,
    TRANSFER_IN,
    TRANSFER_OUT,
    AUDIT_ADJUSTMENT,
    REVERSAL
}

@Serializable
enum class PartyType {
    SUPPLIER,
    CUSTOMER,
    BOTH
}

@Serializable
enum class OrderStatus {
    PENDING,
    PARTIAL,
    DELIVERED,
    CANCELLED
}

@Serializable
enum class ApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED
}

@Serializable
enum class PaymentMode {
    CASH,
    UPI_QR,
    CREDIT_UDHARI,
    INTERNAL_ISSUE
}

@Serializable
enum class MrStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    ORDERED,
    PARTIAL,
    COMPLETED
}

@Serializable
enum class MrPriority {
    LOW,
    NORMAL,
    HIGH,
    URGENT
}

/**
 * Exact fixed-point scaling constants and BigDecimal conversion/formatting helpers.
 *
 * Quantities are stored as scaled [Long] where 1.000 = 1000L (up to 3 decimal places).
 * Money is stored as integer paise [Long] where ₹1.00 = 100L.
 * GST percentages are stored as scaled [Long] where 18.00% = 1800L (basis points).
 */
object Precision {
    const val QTY_SCALE: Long = 1000L
    const val QTY_DECIMAL_PLACES: Int = 3

    const val PAISE_SCALE: Long = 100L
    const val PAISE_DECIMAL_PLACES: Int = 2

    const val PERCENT_SCALE: Long = 100L
    const val PERCENT_DECIMAL_PLACES: Int = 2

    private val QTY_SCALE_BD: BigDecimal = BigDecimal.valueOf(QTY_SCALE)
    private val PAISE_SCALE_BD: BigDecimal = BigDecimal.valueOf(PAISE_SCALE)
    private val PERCENT_DIVISOR_BD: BigDecimal = BigDecimal.valueOf(100L * PERCENT_SCALE) // 10_000
    private val INDIA_LOCALE: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    // --- Quantity Conversions ---

    fun doubleToQtyScaled(value: Double): Long {
        if (!value.isFinite()) return 0L
        return BigDecimal.valueOf(value)
            .multiply(QTY_SCALE_BD)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun qtyScaledToDouble(scaled: Long): Double =
        qtyScaledToBigDecimal(scaled).toDouble()

    fun qtyScaledToBigDecimal(scaled: Long): BigDecimal =
        BigDecimal.valueOf(scaled).divide(QTY_SCALE_BD, QTY_DECIMAL_PLACES, RoundingMode.HALF_UP)

    fun parseQtyToScaled(input: String): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return runCatching {
            BigDecimal(cleaned)
                .multiply(QTY_SCALE_BD)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }

    // --- Money Conversions (Paise) ---

    fun doubleToPaise(value: Double): Long {
        if (!value.isFinite()) return 0L
        return BigDecimal.valueOf(value)
            .multiply(PAISE_SCALE_BD)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun paiseToDouble(paise: Long): Double =
        paiseToBigDecimal(paise).toDouble()

    fun paiseToBigDecimal(paise: Long): BigDecimal =
        BigDecimal.valueOf(paise).divide(PAISE_SCALE_BD, PAISE_DECIMAL_PLACES, RoundingMode.HALF_UP)

    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim()
            .removePrefix("₹")
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty()) return null
        return runCatching {
            BigDecimal(cleaned)
                .multiply(PAISE_SCALE_BD)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }

    // --- Percentage Conversions (Basis Points: 18.00% = 1800L) ---

    fun doubleToPercentScaled(percent: Double): Long {
        if (!percent.isFinite()) return 0L
        return BigDecimal.valueOf(percent)
            .multiply(BigDecimal.valueOf(PERCENT_SCALE))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun percentScaledToDouble(scaled: Long): Double =
        BigDecimal.valueOf(scaled)
            .divide(BigDecimal.valueOf(PERCENT_SCALE), PERCENT_DECIMAL_PLACES, RoundingMode.HALF_UP)
            .toDouble()

    // --- Exact Arithmetic ---

    /**
     * Calculates exact line value in paise for a scaled quantity and unit cost/price in paise.
     * Example: 2.500 kg (2500L) * ₹40.00 (4000L) = ₹100.00 (10000L).
     */
    fun lineTotalPaise(qtyScaled: Long, unitAmountPaise: Long): Long {
        if (qtyScaled == 0L || unitAmountPaise == 0L) return 0L
        return BigDecimal.valueOf(qtyScaled)
            .multiply(BigDecimal.valueOf(unitAmountPaise))
            .divide(QTY_SCALE_BD, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Calculates GST tax amount in paise from a taxable amount in paise and GST basis points.
     * Example: ₹100.00 (10000L) at 18.00% (1800L) = ₹18.00 (1800L).
     */
    fun taxAmountPaise(taxablePaise: Long, gstPercentScaled: Long): Long {
        if (taxablePaise == 0L || gstPercentScaled == 0L) return 0L
        return BigDecimal.valueOf(taxablePaise)
            .multiply(BigDecimal.valueOf(gstPercentScaled))
            .divide(PERCENT_DIVISOR_BD, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Computes moving weighted average unit cost in paise using exact BigDecimal arithmetic.
     */
    fun weightedAvgCostPaise(
        currentQtyScaled: Long,
        currentAvgCostPaise: Long,
        incomingQtyScaled: Long,
        incomingUnitCostPaise: Long
    ): Long {
        if (incomingQtyScaled <= 0L) return currentAvgCostPaise.coerceAtLeast(0L)
        if (currentQtyScaled <= 0L) return incomingUnitCostPaise.coerceAtLeast(0L)

        val currentValue = BigDecimal.valueOf(currentQtyScaled)
            .multiply(BigDecimal.valueOf(currentAvgCostPaise))
        val incomingValue = BigDecimal.valueOf(incomingQtyScaled)
            .multiply(BigDecimal.valueOf(incomingUnitCostPaise))
        val totalQty = BigDecimal.valueOf(currentQtyScaled)
            .add(BigDecimal.valueOf(incomingQtyScaled))

        return currentValue
            .add(incomingValue)
            .divide(totalQty, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Converts a scaled quantity entered in a secondary unit (e.g. 2.500 Cartons)
     * into the item's base unit using exact BigDecimal arithmetic.
     * Example: 2.500 (2500L) * 12.000 pcs/carton (12000L) / 1000L = 30.000 pcs (30000L).
     */
    fun convertToBaseQtyScaled(enteredQtyScaled: Long, factorToBaseScaled: Long): Long {
        if (enteredQtyScaled == 0L || factorToBaseScaled <= 0L) return 0L
        return BigDecimal.valueOf(enteredQtyScaled)
            .multiply(BigDecimal.valueOf(factorToBaseScaled))
            .divide(QTY_SCALE_BD, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Computes exact audit variance: Physical - System.
     */
    fun varianceScaled(physicalQtyScaled: Long, systemQtyScaled: Long): Long =
        Math.subtractExact(physicalQtyScaled, systemQtyScaled)

    // --- UI Formatting Helpers ---

    fun formatQty(
        qtyScaled: Long,
        trimTrailingZeros: Boolean = true,
        maxDecimals: Int = QTY_DECIMAL_PLACES
    ): String {
        val bd = qtyScaledToBigDecimal(qtyScaled).setScale(maxDecimals, RoundingMode.HALF_UP)
        val normalized = if (trimTrailingZeros) bd.stripTrailingZeros() else bd
        return if (normalized.compareTo(BigDecimal.ZERO) == 0) {
            if (trimTrailingZeros) "0" else bd.toPlainString()
        } else {
            normalized.toPlainString()
        }
    }

    fun formatQtyWithUnit(qtyScaled: Long, unit: String): String {
        val formatted = formatQty(qtyScaled)
        return if (unit.isBlank()) formatted else "$formatted ${unit.trim()}"
    }

    fun formatRupees(
        paise: Long,
        includeSymbol: Boolean = true,
        showDecimalsWhenZero: Boolean = true
    ): String {
        val isNegative = paise < 0L
        val absBd = paiseToBigDecimal(if (isNegative) -paise else paise)
        val hasFraction = paise % PAISE_SCALE != 0L
        val pattern = if (showDecimalsWhenZero || hasFraction) "#,##0.00" else "#,##0"
        val symbols = DecimalFormatSymbols(INDIA_LOCALE)
        val formatted = formatIndianNumber(absBd, pattern, symbols)
        val prefix = buildString {
            if (isNegative) append('-')
            if (includeSymbol) append('₹')
        }
        return "$prefix$formatted"
    }

    fun formatPercent(percentScaled: Long): String {
        val bd = BigDecimal.valueOf(percentScaled)
            .divide(BigDecimal.valueOf(PERCENT_SCALE), PERCENT_DECIMAL_PLACES, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        val text = if (bd.compareTo(BigDecimal.ZERO) == 0) "0" else bd.toPlainString()
        return "$text%"
    }

    private fun formatIndianNumber(
        value: BigDecimal,
        pattern: String,
        symbols: DecimalFormatSymbols
    ): String {
        val includeDecimals = pattern.endsWith(".00")
        val scaled = if (includeDecimals) {
            value.setScale(2, RoundingMode.HALF_UP)
        } else {
            value.setScale(0, RoundingMode.HALF_UP)
        }
        val plain = scaled.toPlainString()
        val dotIndex = plain.indexOf('.')
        val integerPart = if (dotIndex >= 0) plain.substring(0, dotIndex) else plain
        val fractionPart = if (dotIndex >= 0) plain.substring(dotIndex) else ""

        if (integerPart.length <= 3) {
            return integerPart + fractionPart
        }

        val lastThree = integerPart.takeLast(3)
        val remaining = integerPart.dropLast(3)
        val groupedRemaining = remaining.reversed()
            .chunked(2)
            .joinToString(symbols.groupingSeparator.toString())
            .reversed()

        return "$groupedRemaining${symbols.groupingSeparator}$lastThree$fractionPart"
    }
}

// Convenient extension wrappers
fun Double.toQtyScaled(): Long = Precision.doubleToQtyScaled(this)
fun Long.qtyScaledToDouble(): Double = Precision.qtyScaledToDouble(this)
fun Long.formatQty(trimTrailingZeros: Boolean = true): String =
    Precision.formatQty(this, trimTrailingZeros = trimTrailingZeros)

fun Double.toPaise(): Long = Precision.doubleToPaise(this)
fun Long.paiseToDouble(): Double = Precision.paiseToDouble(this)
fun Long.formatRupees(includeSymbol: Boolean = true, showDecimalsWhenZero: Boolean = true): String =
    Precision.formatRupees(this, includeSymbol = includeSymbol, showDecimalsWhenZero = showDecimalsWhenZero)
