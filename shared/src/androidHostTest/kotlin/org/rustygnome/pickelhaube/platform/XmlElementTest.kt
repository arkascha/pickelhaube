package org.rustygnome.pickelhaube.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class XmlElementTest {

    @Test
    fun `writes back what it read, with changed attributes`() {
        val root = XmlElement.parse(
            "<?xml version=\"1.0\"?><contact><person><realName>A &amp; B</realName></person>" +
                "<telephony><number type=\"home\" quickdial=\"7\">1</number><number type='x&quot;y'/></telephony></contact>",
        )
        val (first, second) = root.elements("number")
        first.removeAttribute("quickdial")
        second.setAttribute("quickdial", "08")
        assertEquals(
            "<?xml version=\"1.0\" encoding=\"utf-8\"?><contact><person><realName>A &amp; B</realName></person>" +
                "<telephony><number type=\"home\">1</number><number type=\"x&quot;y\" quickdial=\"08\"/></telephony></contact>",
            XmlElement.document(root),
        )
        assertEquals("A & B1", root.textContent)
    }
}
