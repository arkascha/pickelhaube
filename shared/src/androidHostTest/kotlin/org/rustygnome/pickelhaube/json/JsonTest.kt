package org.rustygnome.pickelhaube.json

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** The app's own JSON (for all platforms) reads and writes what org.json does. */
class JsonTest {

    private val sample = """{"id":"a-1","name":"Büro \"oben\"","port":49000,"https":true,"cert":"MIIC/+x==",""" +
        """"access":{"BoxAdmin":"readwrite","Phone":"read"},"list":[1,2.5,"x",null,{"a":[]},{}],"big":12345678901,""" +
        """"text":"tab\tnew\nline\u0001 ä 😀"}"""

    @Test
    fun `writes compact text as Android does`() {
        assertEquals(
            """{"id":"a-1","name":"Büro \"oben\"","port":49000,"https":true,"cert":"MIIC\/+x==",""" +
                """"access":{"BoxAdmin":"readwrite","Phone":"read"},"list":[1,2.5,"x",null,{"a":[]},{}],"big":12345678901,""" +
                """"text":"tab\tnew\nline\u0001 ä 😀"}""",
            JSONObject(sample).toString(),
        )
    }

    @Test
    fun `writes indented text as Android does`() {
        assertEquals(
            """
            {
              "id": "a-1",
              "name": "Büro \"oben\"",
              "port": 49000,
              "https": true,
              "cert": "MIIC\/+x==",
              "access": {
                "BoxAdmin": "readwrite",
                "Phone": "read"
              },
              "list": [
                1,
                2.5,
                "x",
                null,
                {
                  "a": []
                },
                {}
              ],
              "big": 12345678901,
              "text": "tab\tnew\nline\u0001 ä 😀"
            }
            """.trimIndent(),
            JSONObject(sample).toString(2),
        )
    }

    @Test
    fun `reads back what it wrote`() {
        val o = JSONObject(sample)
        assertEquals(o, JSONObject(o.toString()))
        assertEquals(o, JSONObject(o.toString(2)))
        assertEquals("Büro \"oben\"", o.getString("name"))
        assertEquals("tab\tnew\nline\u0001 ä 😀", o.getString("text"))
        assertEquals(12345678901L, o.getLong("big"))
        assertEquals(listOf("BoxAdmin", "Phone"), o.getJSONObject("access").keys().asSequence().toList())
    }

    @Test
    fun `converts values as Android does`() {
        val o = JSONObject("""{"n":"12","b":"TRUE","i":7,"d":2.0,"s":"x"}""")
        assertEquals(12, o.optInt("n", 0))
        assertEquals(true, o.optBoolean("b", false))
        assertEquals("7", o.getString("i"))
        assertEquals("2", o.optString("d"))
        assertEquals(5, o.optInt("missing", 5))
        assertEquals(5, o.optInt("s", 5))
        assertEquals("", o.optString("missing"))
        assertNull(o.optJSONObject("s"))
        assertThrows(JSONException::class.java) { o.getString("missing") }
        assertThrows(JSONException::class.java) { o.getJSONArray("s") }
        assertThrows(JSONException::class.java) { JSONObject("[1]") }
        assertThrows(JSONException::class.java) { JSONArray("{\"a\":1") }
    }

    @Test
    fun `leaves out null and takes maps`() {
        val o = JSONObject().put("a", 1).put("b", null).put("m", JSONObject(mapOf("x" to 1, "y" to "z")))
        assertEquals("""{"a":1,"m":{"x":1,"y":"z"}}""", o.toString())
        assertEquals("[]", JSONArray().toString(2))
        assertEquals("{}", JSONObject().toString(2))
    }
}
