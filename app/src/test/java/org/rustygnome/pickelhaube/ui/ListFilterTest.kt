package org.rustygnome.pickelhaube.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.rustygnome.pickelhaube.tr064.DialingCodes

class ListFilterTest {

    private val key = { n: String -> numberKey(n, "", DialingCodes(countryCode = "49", areaCode = "30")) }
    private fun matches(filter: String, name: String?, vararg numbers: String) = entryMatches(filter, name, numbers.toList(), key)

    @Test
    fun `nothing typed matches all`() {
        assertTrue(matches("", "Anna", "030 1234567"))
        assertTrue(matches("  ", null, "030 1234567"))
    }

    @Test
    fun `a name by its letters, anywhere in it`() {
        assertTrue(matches("anna", "Anna Becker", "030 1"))
        assertTrue(matches("beck", "Anna Becker", "030 1"))
        assertFalse(matches("otto", "Anna Becker", "030 1"))
    }

    @Test
    fun `digits find numbers however written, and names on the keys`() {
        assertTrue(matches("1234", "Anna", "030 123456"))
        assertTrue(matches("030123", null, "030-12 34"))
        assertTrue(matches("2662", "Anna Becker", "0171 9"))
        assertFalse(matches("7777", "Anna Becker", "0171 9"))
    }
}
