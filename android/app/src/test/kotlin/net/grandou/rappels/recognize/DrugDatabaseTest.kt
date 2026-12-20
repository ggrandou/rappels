package net.grandou.rappels.recognize

import java.io.File
import net.grandou.rappels.BuildConfig
import net.grandou.rappels.ocr.PackQuantity
import net.grandou.rappels.ui.findItemIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class DrugDatabaseTest {
    @Test fun readsALine() {
        val product = DrugEntry.product("3400900000000\tEXEMPLE 500 mg, comprimé pelliculé\tcomprimé pelliculé\t30\tcomprimé\t1")
        assertEquals(Product("EXEMPLE 500 mg", PackQuantity(30, "comprimé"), "tablet", "comprimé pelliculé"), product)
    }

    @Test fun creamsAndDropsAreCountedByContainer() {
        val drops = DrugEntry.product("3400934053290\tMULTICROM 2 %, collyre en solution\tcollyre en solution\t10\tml\t0\tflacon")
        assertEquals(PackQuantity(1, "flacon", container = true, content = PackQuantity(10, "ml", approximate = true)), drops?.quantity)
        assertEquals("eyedropper", drops?.iconKey)
        assertEquals(PackQuantity(1, "tube", container = true, content = PackQuantity(30, "g", approximate = true)),
            DrugEntry.product("3400933863593\tECONAZOLE TEVA SANTE 1 POUR CENT, crème\tcrème\t30\tg\t0\ttube")?.quantity)
    }

    @Test fun aSprayKeepsItsDosesAsContent() {
        val spray = DrugEntry.product("1\tVENTOLINE 100 microgrammes/dose, suspension pour inhalation\tsuspension pour inhalation\t200\tdose\t1\tflacon")
        assertEquals(PackQuantity(200, "dose", approximate = true), spray?.quantity?.content)
    }

    @Test fun volumesAreToBeCheckedAndSingleOnesLeftOut() {
        assertEquals(true, DrugEntry.product("1\tA, sirop\tsirop\t150\tml\t0")?.quantity?.approximate)
        assertNull(DrugEntry.product("1\tA, sirop\tsirop\t1\tflacon\t1")?.quantity)
        assertNull(DrugEntry.product("1\tA, sirop\tsirop\t1.14\tml\t0")?.quantity)
    }

    @Test fun onlyThirteenDigitsCanBeACip13() {
        assertEquals("3400935955838", DrugEntry.cip13("3400935955838"))
        assertNull(DrugEntry.cip13("96385074"))
        assertNull(DrugEntry.cip13("https://x.org"))
    }

    @Test fun everyLineOfTheEmbeddedDatabaseIsUsable() {
        assumeTrue(BuildConfig.ENGINE_BDPM) // the database is only downloaded then
        val lines = File("build/generated/bdpm/assets/bdpm/presentations.tsv").readLines()
        assertTrue(lines.size > 10000)
        assertEquals(lines.size, lines.map { it.substringBefore('\t') }.toSet().size)
        lines.forEach { line ->
            assertNotNull(line, DrugEntry.cip13(line.substringBefore('\t')))
            val product = DrugEntry.product(line)
            assertNotNull(line, product)
            assertNotNull(line, findItemIcon(product!!.iconKey))
        }
    }
}
