package com.nimons360.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomPinCatalogTest {

    @Test
    fun `catalog contains unique secure png downloads`() {
        val pins = CustomPinCatalog.downloadablePins

        assertEquals(5, pins.size)
        assertEquals(
            listOf(
                "https://mad.labpro.hmif.dev/assets/pin/lizard.png",
                "https://mad.labpro.hmif.dev/assets/pin/moon.png",
                "https://mad.labpro.hmif.dev/assets/pin/redpin.png",
                "https://mad.labpro.hmif.dev/assets/pin/smile.png",
                "https://mad.labpro.hmif.dev/assets/pin/star.png",
            ),
            pins.map { it.url },
        )
        assertEquals(pins.size, pins.map { it.id }.distinct().size)
        assertTrue(pins.none { it.id == CustomPinCatalog.DEFAULT_PIN_ID })
        assertTrue(pins.all { it.url.startsWith("https://") && it.url.endsWith(".png") })
        assertTrue(pins.all { CustomPinCatalog.find(it.id) == it })
    }
}
