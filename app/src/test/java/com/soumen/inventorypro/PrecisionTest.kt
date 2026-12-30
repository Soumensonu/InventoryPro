package com.soumen.inventorypro

import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.formatQty
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.model.toPaise
import com.soumen.inventorypro.core.model.toQtyScaled
import org.junit.Assert.assertEquals
import org.junit.Test

class PrecisionTest {

    @Test
    fun `quantity scaling preserves three decimal places without drift`() {
        assertEquals(2500L, 2.5.toQtyScaled())
        assertEquals(125L, 0.125.toQtyScaled())
        assertEquals(1000L, 1.0.toQtyScaled())
        assertEquals("2.5", 2500L.formatQty())
        assertEquals("0.125", 125L.formatQty())
        assertEquals("2.500", 2500L.formatQty(trimTrailingZeros = false))
        assertEquals("0.125 L", Precision.formatQtyWithUnit(125L, "L"))
    }

    @Test
    fun `money scaling converts to paise accurately including edge rounding`() {
        assertEquals(100L, 1.0.toPaise())
        assertEquals(101L, 1.005.toPaise())
        assertEquals(12345678L, Precision.parseRupeesToPaise("₹1,23,456.78"))
        assertEquals("₹1,23,456.78", 12345678L.formatRupees())
        assertEquals("₹1,000", 100000L.formatRupees(showDecimalsWhenZero = false))
        assertEquals("-₹50.25", (-5025L).formatRupees())
    }

    @Test
    fun `line total, GST tax, and weighted average cost use exact arithmetic`() {
        // 2.500 kg @ ₹40.00 = ₹100.00
        assertEquals(10000L, Precision.lineTotalPaise(qtyScaled = 2500L, unitAmountPaise = 4000L))
        // ₹100.00 @ 18% GST = ₹18.00
        assertEquals(1800L, Precision.taxAmountPaise(taxablePaise = 10000L, gstPercentScaled = 1800L))
        // 10 pcs @ ₹100 + 10 pcs @ ₹150 => avg ₹125
        assertEquals(
            12500L,
            Precision.weightedAvgCostPaise(
                currentQtyScaled = 10_000L,
                currentAvgCostPaise = 10_000L,
                incomingQtyScaled = 10_000L,
                incomingUnitCostPaise = 15_000L
            )
        )
    }
}
