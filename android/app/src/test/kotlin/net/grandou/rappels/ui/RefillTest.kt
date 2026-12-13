package net.grandou.rappels.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RefillTest {
    @Test fun whatTheLastPhotoFilledDoesNotOutliveIt() {
        assertEquals("gélule", refill("comprimé", "comprimé", "gélule", "unité"))
        assertEquals("unité", refill("comprimé", "comprimé", null, "unité"))
        // Changed by the user since, or never filled: it stays
        assertEquals("paire", refill("paire", "comprimé", null, "unité"))
        assertEquals("paire", refill("paire", null, null, "unité"))
        assertEquals(null, refill<String?>("tablet", "tablet", null, null))
    }
}
