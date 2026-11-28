package org.rustygnome.pickelhaube.json

/**
 * The part of the org.json API the app uses, for all platforms – with Android's behaviour: values
 * are converted where they can be (`getString` of a number, `optInt` of "12", `optBoolean` of
 * "true"), and the text is written as Android writes it (compact, `/` escaped). Values are null,
 * Boolean, Int, Long, Double, String, [JSONObject] and [JSONArray].
 */
class JSONException(message: String, cause: Throwable? = null) : Exception(message, cause)

class JSONObject() {
    private val values = LinkedHashMap<String, Any>()

    /** Parses [json], an object. */
    constructor(json: String) : this() {
        val parsed = JsonReader(json).readValueAtEnd()
        if (parsed !is JSONObject) throw JSONException("Value of type ${typeOf(parsed)} cannot be converted to JSONObject")
        values.putAll(parsed.values)
    }

    /** The entries of [map], keys as text. */
    constructor(map: Map<*, *>) : this() {
        map.forEach { (k, v) -> if (k != null && v != null) values[k.toString()] = wrap(v) }
    }

    fun length(): Int = values.size

    fun has(name: String): Boolean = name in values

    fun keys(): Iterator<String> = values.keys.toList().iterator()

    /** Sets [name] to [value]; null removes it. */
    fun put(name: String, value: Any?): JSONObject {
        if (value == null) values.remove(name) else {
            if (value is Double && (value.isNaN() || value.isInfinite())) throw JSONException("Forbidden numeric value: $value")
            values[name] = wrap(value)
        }
        return this
    }

    fun remove(name: String): Any? = values.remove(name)

    fun opt(name: String): Any? = values[name]

    fun isNull(name: String): Boolean = values[name] == null

    fun get(name: String): Any = values[name] ?: throw JSONException("No value for $name")

    fun optString(name: String, fallback: String = ""): String = values[name]?.let(::text) ?: fallback

    fun getString(name: String): String = text(get(name))

    fun optBoolean(name: String, fallback: Boolean = false): Boolean = values[name]?.let(::toBoolean) ?: fallback

    fun getBoolean(name: String): Boolean = toBoolean(get(name)) ?: throw mismatch(name, "boolean")

    fun optInt(name: String, fallback: Int = 0): Int = values[name]?.let(::toDouble)?.toInt() ?: fallback

    fun getInt(name: String): Int = toDouble(get(name))?.toInt() ?: throw mismatch(name, "int")

    fun optLong(name: String, fallback: Long = 0): Long = values[name]?.let(::toLong) ?: fallback

    fun getLong(name: String): Long = toLong(get(name)) ?: throw mismatch(name, "long")

    fun optJSONObject(name: String): JSONObject? = values[name] as? JSONObject

    fun getJSONObject(name: String): JSONObject = get(name) as? JSONObject ?: throw mismatch(name, "JSONObject")

    fun optJSONArray(name: String): JSONArray? = values[name] as? JSONArray

    fun getJSONArray(name: String): JSONArray = get(name) as? JSONArray ?: throw mismatch(name, "JSONArray")

    private fun mismatch(name: String, type: String) =
        JSONException("Value ${values[name]} at $name of type ${typeOf(values[name])} cannot be converted to $type")

    override fun toString(): String = buildString { write(this, 0, 0) }

    /** As Android writes it with [indentSpaces]: one value a line, `"name": value`. */
    fun toString(indentSpaces: Int): String = buildString { write(this, indentSpaces, 0) }

    internal fun write(out: StringBuilder, indent: Int, level: Int) {
        out.append('{')
        var first = true
        for ((k, v) in values) {
            if (!first) out.append(',')
            first = false
            newline(out, indent, level + 1)
            quote(k, out)
            out.append(':')
            if (indent > 0) out.append(' ')
            writeValue(v, out, indent, level + 1)
        }
        if (!first) newline(out, indent, level)
        out.append('}')
    }

    override fun equals(other: Any?): Boolean = other is JSONObject && other.values == values

    override fun hashCode(): Int = values.hashCode()
}

class JSONArray() {
    private val values = ArrayList<Any?>()

    /** Parses [json], an array. */
    constructor(json: String) : this() {
        val parsed = JsonReader(json).readValueAtEnd()
        if (parsed !is JSONArray) throw JSONException("Value of type ${typeOf(parsed)} cannot be converted to JSONArray")
        values.addAll(parsed.values)
    }

    constructor(items: Collection<*>) : this() {
        items.forEach { values += it?.let(::wrap) }
    }

    fun length(): Int = values.size

    fun put(value: Any?): JSONArray {
        values += value?.let(::wrap)
        return this
    }

    fun opt(index: Int): Any? = values.getOrNull(index)

    fun get(index: Int): Any = values.getOrNull(index) ?: throw JSONException("Value at $index is null or missing")

    fun getString(index: Int): String = text(get(index))

    fun optString(index: Int, fallback: String = ""): String = opt(index)?.let(::text) ?: fallback

    fun getInt(index: Int): Int = toDouble(get(index))?.toInt() ?: throw JSONException("Value at $index is no int")

    fun getJSONObject(index: Int): JSONObject = get(index) as? JSONObject ?: throw JSONException("Value at $index is no JSONObject")

    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject

    fun getJSONArray(index: Int): JSONArray = get(index) as? JSONArray ?: throw JSONException("Value at $index is no JSONArray")

    override fun toString(): String = buildString { write(this, 0, 0) }

    fun toString(indentSpaces: Int): String = buildString { write(this, indentSpaces, 0) }

    internal fun write(out: StringBuilder, indent: Int, level: Int) {
        out.append('[')
        values.forEachIndexed { i, v ->
            if (i > 0) out.append(',')
            newline(out, indent, level + 1)
            writeValue(v, out, indent, level + 1)
        }
        if (values.isNotEmpty()) newline(out, indent, level)
        out.append(']')
    }

    override fun equals(other: Any?): Boolean = other is JSONArray && other.values == values

    override fun hashCode(): Int = values.hashCode()
}

private fun wrap(value: Any): Any = when (value) {
    is JSONObject, is JSONArray, is String, is Boolean, is Int, is Long, is Double -> value
    is Float -> value.toDouble()
    is Short -> value.toInt()
    is Byte -> value.toInt()
    is Map<*, *> -> JSONObject(value)
    is Collection<*> -> JSONArray(value)
    is Char -> value.toString()
    else -> value.toString()
}

private fun typeOf(value: Any?): String = when (value) {
    null -> "null"
    is JSONObject -> "JSONObject"
    is JSONArray -> "JSONArray"
    else -> value::class.simpleName ?: "?"
}

/** As Android's JSON: any value as text, numbers as written. */
private fun text(value: Any): String = when (value) {
    is Double -> numberText(value)
    else -> value.toString()
}

private fun toBoolean(value: Any): Boolean? = when (value) {
    is Boolean -> value
    is String -> when {
        value.equals("true", ignoreCase = true) -> true
        value.equals("false", ignoreCase = true) -> false
        else -> null
    }
    else -> null
}

private fun toDouble(value: Any): Double? = when (value) {
    is Int -> value.toDouble()
    is Long -> value.toDouble()
    is Double -> value
    is String -> value.trim().toDoubleOrNull()
    else -> null
}

private fun toLong(value: Any): Long? = when (value) {
    is Int -> value.toLong()
    is Long -> value
    is Double -> value.toLong()
    is String -> value.trim().let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
    else -> null
}

/** A whole double without its fraction ("12" rather than "12.0"), as Android writes it. */
private fun numberText(d: Double): String =
    if (d == kotlin.math.floor(d) && kotlin.math.abs(d) < 9.0E18) d.toLong().toString() else d.toString()

private fun newline(out: StringBuilder, indent: Int, level: Int) {
    if (indent == 0) return
    out.append('\n')
    repeat(indent * level) { out.append(' ') }
}

private fun writeValue(v: Any?, out: StringBuilder, indent: Int, level: Int) {
    when (v) {
        null -> out.append("null")
        is JSONObject -> v.write(out, indent, level)
        is JSONArray -> v.write(out, indent, level)
        is String -> quote(v, out)
        is Double -> out.append(numberText(v))
        else -> out.append(v.toString())
    }
}

private fun quote(s: String, out: StringBuilder) {
    out.append('"')
    for (c in s) {
        when (c) {
            '"', '\\', '/' -> out.append('\\').append(c)
            '\t' -> out.append("\\t")
            '\b' -> out.append("\\b")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\u000C' -> out.append("\\f")
            else -> if (c.code <= 0x1F) {
                out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            } else out.append(c)
        }
    }
    out.append('"')
}

/** A JSON parser for [JSONObject] and [JSONArray]. */
private class JsonReader(private val s: String) {
    private var pos = 0

    fun readValueAtEnd(): Any? {
        val value = readValue()
        skipSpace()
        if (pos < s.length) fail("Unexpected text after the value")
        return value
    }

    private fun readValue(): Any? {
        skipSpace()
        if (pos >= s.length) fail("End of input")
        return when (val c = s[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"', '\'' -> readString(c)
            else -> readLiteral()
        }
    }

    private fun readObject(): JSONObject {
        pos++
        val o = JSONObject()
        skipSpace()
        if (peek() == '}') {
            pos++
            return o
        }
        while (true) {
            skipSpace()
            val key = when (val c = peek()) {
                '"', '\'' -> readString(c)
                else -> readLiteral().toString()
            }
            skipSpace()
            if (peek() != ':') fail("Expected ':' after $key")
            pos++
            o.put(key, readValue())
            skipSpace()
            when (peek()) {
                ',', ';' -> pos++
                '}' -> {
                    pos++
                    return o
                }
                else -> fail("Unterminated object")
            }
        }
    }

    private fun readArray(): JSONArray {
        pos++
        val a = JSONArray()
        skipSpace()
        if (peek() == ']') {
            pos++
            return a
        }
        while (true) {
            a.put(readValue())
            skipSpace()
            when (peek()) {
                ',', ';' -> pos++
                ']' -> {
                    pos++
                    return a
                }
                else -> fail("Unterminated array")
            }
        }
    }

    private fun readString(quote: Char): String {
        pos++
        val out = StringBuilder()
        while (true) {
            if (pos >= s.length) fail("Unterminated string")
            val c = s[pos++]
            when (c) {
                quote -> return out.toString()
                '\\' -> {
                    if (pos >= s.length) fail("Unterminated escape")
                    when (val e = s[pos++]) {
                        'u' -> {
                            if (pos + 4 > s.length) fail("Unterminated escape")
                            out.append(s.substring(pos, pos + 4).toIntOrNull(16)?.toChar() ?: fail("Bad escape"))
                            pos += 4
                        }
                        't' -> out.append('\t')
                        'b' -> out.append('\b')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        'f' -> out.append('\u000C')
                        else -> out.append(e)
                    }
                }
                else -> out.append(c)
            }
        }
    }

    private fun readLiteral(): Any? {
        val start = pos
        while (pos < s.length && s[pos] !in " \t\r\n{}[]:,;\"'") pos++
        val literal = s.substring(start, pos)
        if (literal.isEmpty()) fail("Expected a value")
        return when {
            literal == "null" -> null
            literal.equals("true", ignoreCase = true) -> true
            literal.equals("false", ignoreCase = true) -> false
            '.' !in literal && 'e' !in literal && 'E' !in literal -> literal.toLongOrNull()?.let { l ->
                if (l in Int.MIN_VALUE..Int.MAX_VALUE) l.toInt() else l
            } ?: literal.toDoubleOrNull() ?: literal
            else -> literal.toDoubleOrNull() ?: literal
        }
    }

    private fun peek(): Char? = s.getOrNull(pos)

    private fun skipSpace() {
        while (pos < s.length) {
            val c = s[pos]
            when {
                c.isWhitespace() -> pos++
                // Comments, as Android's parser allows them.
                s.startsWith("//", pos) || c == '#' -> pos = s.indexOf('\n', pos).let { if (it < 0) s.length else it }
                s.startsWith("/*", pos) -> pos = s.indexOf("*/", pos + 2).let { if (it < 0) fail("Unterminated comment") else it + 2 }
                else -> return
            }
        }
    }

    private fun fail(message: String): Nothing = throw JSONException("$message at character $pos of $s".take(400))
}
