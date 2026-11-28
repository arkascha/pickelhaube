package org.rustygnome.pickelhaube.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HttpUrlTest {

    @Test
    fun `reads the parts of the box' URLs`() {
        val url = HttpUrl.parse("https://192.168.178.1:49443/phonebook.lua?sid=abc&pbid=0")!!
        assertEquals("https", url.scheme)
        assertEquals("192.168.178.1", url.host)
        assertEquals(49443, url.port)
        assertEquals("/phonebook.lua", url.encodedPath)
        assertEquals("sid=abc&pbid=0", url.encodedQuery)
        assertEquals("https://192.168.178.1:49443/phonebook.lua?sid=abc&pbid=0", url.toString())
    }

    @Test
    fun `knows default ports and IPv6 hosts`() {
        assertEquals(80, HttpUrl.parse("http://fritz.box")!!.port)
        assertEquals("http://fritz.box/", HttpUrl.parse("http://fritz.box")!!.toString())
        val v6 = HttpUrl.parse("http://[fd00::1]:49000/tr64desc.xml")!!
        assertEquals("fd00::1", v6.host)
        assertEquals("http://[fd00::1]:49000/tr64desc.xml", v6.toString())
        assertNull(HttpUrl.parse("ftp://fritz.box/"))
        assertNull(HttpUrl.parse("http://fritz.box:99999/"))
    }

    @Test
    fun `sets a query parameter in place of the one there`() {
        val url = HttpUrl.parse("http://fritz.box:49000/calllist.lua?sid=1&max=10")!!
        assertEquals("http://fritz.box:49000/calllist.lua?sid=1&max=150", url.withQueryParameter("max", "150").toString())
        assertEquals("http://fritz.box/x?a%20b=%C3%BC", HttpUrl.parse("http://fritz.box/x")!!.withQueryParameter("a b", "ü").toString())
    }

    @Test
    fun `takes another scheme, host and port as OkHttp did`() {
        val given = HttpUrl.parse("http://192.168.178.1:49000/phonebook.lua?sid=abc")!!
        val base = HttpUrl.parse("https://fritz.box:49443")!!
        assertEquals(
            okhttp3.HttpUrl.Builder().scheme("https").host("fritz.box").port(49443).encodedPath("/phonebook.lua").encodedQuery("sid=abc").build().toString(),
            given.copy(scheme = base.scheme, host = base.host, port = base.port).toString(),
        )
    }
}
