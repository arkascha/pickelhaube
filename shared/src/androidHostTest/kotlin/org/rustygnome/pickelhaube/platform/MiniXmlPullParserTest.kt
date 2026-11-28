package org.rustygnome.pickelhaube.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The app's own XML parser (for iOS) reports the same events as Android's (here kxml2). */
class MiniXmlPullParserTest {

    private fun events(parser: XmlPullParser): List<String> = buildList {
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            add(
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> "<${parser.name} d=${parser.depth}" +
                        (0 until parser.attributeCount).joinToString("") { " ${parser.getAttributeName(it)}=${parser.getAttributeValue(it)}" } +
                        " type=${parser.getAttributeValue(null, "type")}>"
                    XmlPullParser.END_TAG -> "</${parser.name} d=${parser.depth}>"
                    XmlPullParser.TEXT -> "'${parser.text}' d=${parser.depth}"
                    else -> "?${parser.eventType}"
                },
            )
        }
    }

    private fun assertSameEvents(xml: String) {
        for (namespaceAware in listOf(false, true)) {
            assertEquals(
                "namespace aware: $namespaceAware",
                events(newXmlPullParser(xml, namespaceAware)),
                events(MiniXmlPullParser(xml, namespaceAware)),
            )
        }
    }

    @Test
    fun `reads a SOAP answer`() = assertSameEvents(
        "<?xml version=\"1.0\"?>\n<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
            "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">\n<s:Body>\n" +
            "<u:GetInfoResponse xmlns:u=\"urn:dslforum-org:service:DeviceInfo:1\">\n" +
            "<NewModelName>FRITZ!Box 7590</NewModelName>\n<NewDescription>FRITZ!Box 7590 &amp; more</NewDescription>\n" +
            "</u:GetInfoResponse>\n</s:Body>\n</s:Envelope>\n",
    )

    @Test
    fun `reads a phone book with attributes, empty elements and entities`() = assertSameEvents(
        "<?xml version=\"1.0\" encoding=\"utf-8\"?><phonebooks><phonebook owner=\"0\" name=\"Fam &amp; Friends\">" +
            "<contact><category>0</category><person><realName>M&#252;ller &lt;Hans&gt; &quot;Hansi&quot;</realName></person>" +
            "<telephony nid='2'><number type=\"home\" quickdial=\"7\" prio=\"1\" id=\"0\">030 123</number>" +
            "<number type=\"mobile\" prio=\"0\" id=\"1\" /></telephony><services/><setup/>" +
            "<uniqueid>12</uniqueid></contact></phonebook></phonebooks>",
    )

    @Test
    fun `reads CDATA and skips comments and processing instructions`() = assertSameEvents(
        "<?xml version=\"1.0\"?><!-- list --><root><Call><!-- one --><Name><![CDATA[A <b> & c]]> and more</Name>" +
            "<?pi data?><Date>21.10.26 14:30</Date></Call>\n  <Call><Name>x</Name></Call></root><!-- end -->",
    )

    @Test
    fun `reads a device description with a default namespace`() = assertSameEvents(
        "<?xml version=\"1.0\"?>\n<root xmlns=\"urn:dslforum-org:device-1-0\">\n<specVersion><major>1</major></specVersion>" +
            "<systemVersion><Display>256.08.20</Display></systemVersion>\n<device><UDN>uuid:7580</UDN></device>\n</root>",
    )

    @Test
    fun `reads characters beyond the BMP`() {
        val parser = MiniXmlPullParser("<a>&#x1F600;&#128512;</a>")
        parser.next()
        parser.next()
        assertEquals("\uD83D\uDE00\uD83D\uDE00", parser.text)
    }

    @Test
    fun `refuses what is not well-formed`() {
        assertThrows(XmlParseException::class.java) { events(MiniXmlPullParser("<a><b></a>")) }
        assertThrows(XmlParseException::class.java) { events(MiniXmlPullParser("<a><b>")) }
        assertThrows(XmlParseException::class.java) { events(MiniXmlPullParser("<a x=1></a>")) }
    }
}
