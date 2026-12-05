package org.rustygnome.pickelhaube.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.rustygnome.pickelhaube.tr064.DialingCodes

class MobileNetworkTest {

    private val berlin = DialingCodes(countryCode = "49", areaCode = "30")

    @Test
    fun `numbers in full stay as they are, without separators`() {
        assertEquals("0301234567", MobileNetwork.number("030 1234567", berlin))
        assertEquals("+491712345678", MobileNetwork.number("+49 171 2345678", berlin))
        assertEquals("0041441234567", MobileNetwork.number("0041 44 1234567", berlin))
        assertEquals("0301234567", MobileNetwork.number("030 1234567", null))
    }

    @Test
    fun `a local number gets the box' area code`() {
        assertEquals("030234567", MobileNetwork.number("234567", berlin))
        assertEquals("123456", MobileNetwork.number("123456", null))
        assertEquals("123456", MobileNetwork.number("123456", DialingCodes(countryCode = "49")))
        // A country without national prefix: numbers are dialled in full anyway.
        assertEquals("612345678", MobileNetwork.number("612345678", DialingCodes(countryCode = "34", areaCode = "6", nationalPrefix = "")))
    }

    @Test
    fun `service and emergency numbers get no area code`() {
        assertEquals("112", MobileNetwork.number("112", berlin))
        assertEquals("110", MobileNetwork.number("110", berlin))
        assertEquals("116117", MobileNetwork.number("116117", berlin))
        assertEquals("11880", MobileNetwork.number("11880", berlin))
    }

    @Test
    fun `what follows a pause comes along, for the phone to send`() {
        assertEquals("0301234567,42#", MobileNetwork.number("030 1234567 x 42#", berlin))
        assertEquals("030234567,1,2", MobileNetwork.number("234567,,1,2", berlin))
    }

    @Test
    fun `the box' own numbers and codes are none for the mobile network`() {
        assertNull(MobileNetwork.number("**610", berlin))
        assertNull(MobileNetwork.number("**9", berlin))
        assertNull(MobileNetwork.number("*31#0301234567", berlin))
        assertNull(MobileNetwork.number("#96*5*", berlin))
        assertNull(MobileNetwork.number("", berlin))
        assertNull(MobileNetwork.number("anna", berlin))
    }
}
