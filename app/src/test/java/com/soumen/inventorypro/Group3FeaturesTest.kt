package com.soumen.inventorypro

import com.soumen.inventorypro.core.export.XlsxCell
import com.soumen.inventorypro.core.export.XlsxSheet
import com.soumen.inventorypro.core.export.XlsxWriter
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.security.PinHasher
import com.soumen.inventorypro.feature.bom.BomEngine
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Group3FeaturesTest {

    @Test
    fun unitConversion_computesExactBaseQuantity() {
        // 3 cartons * 12 pcs/carton = 36 pcs
        assertEquals(
            36_000L,
            Precision.convertToBaseQtyScaled(enteredQtyScaled = 3_000L, factorToBaseScaled = 12_000L)
        )
        // 2.5 bags * 25 kg/bag = 62.5 kg
        assertEquals(
            62_500L,
            Precision.convertToBaseQtyScaled(enteredQtyScaled = 2_500L, factorToBaseScaled = 25_000L)
        )
        // 0.125 L * 1000 ml/L = 125 ml
        assertEquals(
            125_000L,
            Precision.convertToBaseQtyScaled(enteredQtyScaled = 125L, factorToBaseScaled = 1_000_000L)
        )
        // Base unit (factor = 1.000) returns unchanged quantity
        assertEquals(
            4_750L,
            Precision.convertToBaseQtyScaled(enteredQtyScaled = 4_750L, factorToBaseScaled = Precision.QTY_SCALE)
        )
    }

    @Test
    fun bomProductionCost_computesExactPaisePerUnit() {
        // Total cost ₹300.00 (30000 paise) for 2.500 kg (2500L) => ₹120.00 (12000 paise) per kg
        assertEquals(12_000L, BomEngine.computeUnitProductionCostPaise(30_000L, 2_500L))
        // Total cost ₹100.00 (10000 paise) for 3.000 pcs (3000L) => ₹33.33 (3333 paise) HALF_UP
        assertEquals(3_333L, BomEngine.computeUnitProductionCostPaise(10_000L, 3_000L))
        // Zero guards
        assertEquals(0L, BomEngine.computeUnitProductionCostPaise(0L, 5_000L))
        assertEquals(0L, BomEngine.computeUnitProductionCostPaise(10_000L, 0L))
    }

    @Test
    fun auditVariance_handlesSurplusShortageAndExactMatch() {
        // Physical 12.500 vs System 10.000 => +2.500 surplus
        assertEquals(2_500L, Precision.varianceScaled(physicalQtyScaled = 12_500L, systemQtyScaled = 10_000L))
        // Physical 7.250 vs System 10.000 => -2.750 shortage
        assertEquals(-2_750L, Precision.varianceScaled(physicalQtyScaled = 7_250L, systemQtyScaled = 10_000L))
        // Exact match => 0
        assertEquals(0L, Precision.varianceScaled(physicalQtyScaled = 5_000L, systemQtyScaled = 5_000L))
    }

    @Test
    fun pinHasher_verifiesSha256AndHandlesInvalidInputs() {
        val hash = PinHasher.hashPin("4321")
        assertEquals(64, hash.length)
        assertEquals(hash, PinHasher.hashPin(" 4321 "))
        assertNotEquals(hash, PinHasher.hashPin("1234"))

        assertTrue(PinHasher.verifyPin("4321", hash))
        assertFalse(PinHasher.verifyPin("9999", hash))
        assertFalse(PinHasher.verifyPin("", hash))
        assertFalse(PinHasher.verifyPin("4321", null))
        assertFalse(PinHasher.verifyPin("4321", ""))
    }

    @Test
    fun xlsxWriter_producesValidOoxmlZipPackage() {
        val sheets = listOf(
            XlsxSheet(
                name = "Inventory & Valuation",
                headers = listOf("Item", "Qty", "Value"),
                rows = listOf(
                    listOf(XlsxCell.Text("Salt & Pepper"), XlsxCell.Number(2.5), XlsxCell.Number(150.75))
                )
            ),
            XlsxSheet(
                name = "Audit",
                headers = listOf("Note"),
                rows = listOf(
                    listOf(XlsxCell.Text("Checked <OK>"))
                )
            )
        )

        val bytes = XlsxWriter.buildWorkbookBytes(sheets)
        assertTrue(bytes.isNotEmpty())

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/_rels/workbook.xml.rels"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))

        val sheet1 = entries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue("Special XML characters must be escaped", sheet1.contains("Salt &amp; Pepper"))
        assertTrue("Numeric cell should be preserved", sheet1.contains("<v>150.75</v>"))

        val sheet2 = entries["xl/worksheets/sheet2.xml"].orEmpty()
        assertTrue("Angle brackets must be escaped", sheet2.contains("Checked &lt;OK&gt;"))
    }
}
