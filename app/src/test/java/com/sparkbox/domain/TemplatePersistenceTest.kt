package com.sparkbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplatePersistenceTest {

    @Test
    fun roundTripKeepsTemplates() {
        val list = listOf("早安", "来续个火花 {nickname}", "晚安")
        assertEquals(list, TemplatePersistence.decode(TemplatePersistence.encode(list)))
    }

    @Test
    fun trimsAndDropsBlank() {
        val decoded = TemplatePersistence.decode(TemplatePersistence.encode(listOf("  早安  ", "", "   ")))
        assertEquals(listOf("早安"), decoded)
    }

    @Test
    fun nullOrBadJsonReturnsEmpty() {
        assertTrue(TemplatePersistence.decode(null).isEmpty())
        assertTrue(TemplatePersistence.decode("").isEmpty())
        assertTrue(TemplatePersistence.decode("not-json").isEmpty())
        assertTrue(TemplatePersistence.decode("""{"a":1}""").isEmpty())
    }

    @Test
    fun emptyListRoundTrips() {
        assertTrue(TemplatePersistence.decode(TemplatePersistence.encode(emptyList())).isEmpty())
    }
}
