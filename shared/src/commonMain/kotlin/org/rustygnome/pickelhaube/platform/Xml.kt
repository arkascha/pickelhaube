package org.rustygnome.pickelhaube.platform

/**
 * The part of the XmlPull API (org.xmlpull.v1.XmlPullParser) the app uses, for all platforms: on
 * Android the system's parser behind it, elsewhere [MiniXmlPullParser]. Its events as XmlPull's
 * `next()` reports them: text (with CDATA, entities resolved) in one [TEXT] event, empty elements as
 * a start and an end tag, comments and processing instructions left out.
 */
interface XmlPullParser {
    val eventType: Int

    /** The element's name – without its prefix, when namespace aware – for [START_TAG] and [END_TAG]; else empty. */
    val name: String

    /** The text of a [TEXT] event; else empty. */
    val text: String

    /** How many elements are open: the element's own depth at [START_TAG] and [END_TAG]. */
    val depth: Int

    /** Moves on to the next event and returns its type. */
    fun next(): Int

    /** The value of attribute [name] of the current start tag; [namespace] is not taken into account. */
    fun getAttributeValue(namespace: String?, name: String): String?

    /** How many attributes the current start tag has (-1 for other events). */
    val attributeCount: Int

    fun getAttributeName(index: Int): String

    fun getAttributeValue(index: Int): String

    companion object {
        const val START_DOCUMENT = 0
        const val END_DOCUMENT = 1
        const val START_TAG = 2
        const val END_TAG = 3
        const val TEXT = 4
    }
}

/** A parser for [xml]; [namespaceAware]: element names without their prefixes. */
expect fun newXmlPullParser(xml: String, namespaceAware: Boolean = false): XmlPullParser

/** [xml] is not well-formed. */
class XmlParseException(message: String) : Exception(message)

/**
 * A small XML pull parser of its own, enough for what the box sends (SOAP answers, phone books,
 * call lists): elements, attributes, text, CDATA, character and the predefined entities. Comments,
 * processing instructions and a DOCTYPE are skipped; there is no validation.
 */
class MiniXmlPullParser(private val xml: String, private val namespaceAware: Boolean = false) : XmlPullParser {

    override var eventType: Int = XmlPullParser.START_DOCUMENT
        private set
    override var name: String = ""
        private set
    override var text: String = ""
        private set
    override var depth: Int = 0
        private set

    private var pos = 0
    private val open = ArrayList<String>()
    private var attributes: List<Pair<String, String>> = emptyList()

    /** After an empty element's start tag: its end tag comes next. */
    private var pendingEnd: String? = null
    private var leaveAfterEnd = false

    override fun getAttributeValue(namespace: String?, name: String): String? =
        if (eventType != XmlPullParser.START_TAG) null
        else attributes.firstOrNull { (n, _) -> localName(n) == name || n == name }?.second

    override val attributeCount: Int get() = if (eventType == XmlPullParser.START_TAG) attributes.size else -1

    override fun getAttributeName(index: Int): String =
        attributes[index].first.let { if (namespaceAware) localName(it) else it }

    override fun getAttributeValue(index: Int): String = attributes[index].second

    override fun next(): Int {
        if (eventType == XmlPullParser.END_DOCUMENT) return eventType
        if (leaveAfterEnd) {
            open.removeAt(open.lastIndex)
            depth = open.size
            leaveAfterEnd = false
        }
        attributes = emptyList()
        text = ""
        pendingEnd?.let { end ->
            pendingEnd = null
            return event(XmlPullParser.END_TAG, end).also { leaveAfterEnd = true }
        }
        val content = StringBuilder()
        while (pos < xml.length) {
            if (xml[pos] == '<') {
                when {
                    xml.startsWith("<!--", pos) -> skipPast("-->")
                    xml.startsWith("<![CDATA[", pos) -> {
                        val end = xml.indexOf("]]>", pos + 9).takeIf { it >= 0 } ?: fail("unterminated CDATA")
                        content.append(xml, pos + 9, end)
                        pos = end + 3
                    }
                    xml.startsWith("<?", pos) -> skipPast("?>")
                    xml.startsWith("<!", pos) -> skipDoctype()
                    else -> {
                        // A tag: the text before it first.
                        if (content.isNotEmpty() && open.isNotEmpty()) return textEvent(content.toString())
                        content.setLength(0)
                        return if (xml.startsWith("</", pos)) endTag() else startTag()
                    }
                }
            } else {
                val lt = xml.indexOf('<', pos).let { if (it < 0) xml.length else it }
                content.append(decodeEntities(xml.substring(pos, lt)))
                pos = lt
            }
        }
        if (open.isNotEmpty()) fail("unexpected end of document in <${open.last()}>")
        name = ""
        depth = 0
        eventType = XmlPullParser.END_DOCUMENT
        return eventType
    }

    private fun textEvent(value: String): Int {
        name = ""
        text = value
        depth = open.size
        eventType = XmlPullParser.TEXT
        return eventType
    }

    private fun event(type: Int, qName: String): Int {
        name = if (namespaceAware) localName(qName) else qName
        eventType = type
        return type
    }

    private fun startTag(): Int {
        pos++ // '<'
        val qName = readName()
        val attrs = ArrayList<Pair<String, String>>()
        while (true) {
            skipSpace()
            if (pos >= xml.length) fail("unterminated tag <$qName>")
            when (xml[pos]) {
                '>' -> {
                    pos++
                    break
                }
                '/' -> {
                    if (!xml.startsWith("/>", pos)) fail("bad tag <$qName>")
                    pos += 2
                    pendingEnd = qName
                    break
                }
                else -> {
                    val attr = readName()
                    skipSpace()
                    if (pos >= xml.length || xml[pos] != '=') fail("attribute $attr without value")
                    pos++
                    skipSpace()
                    val quote = xml.getOrNull(pos)?.takeIf { it == '"' || it == '\'' } ?: fail("unquoted attribute $attr")
                    val end = xml.indexOf(quote, pos + 1).takeIf { it >= 0 } ?: fail("unterminated attribute $attr")
                    attrs += attr to decodeEntities(xml.substring(pos + 1, end))
                    pos = end + 1
                }
            }
        }
        open += qName
        depth = open.size
        // Namespace declarations are no attributes to a namespace aware parser.
        attributes = if (namespaceAware) attrs.filterNot { (n, _) -> n == "xmlns" || n.startsWith("xmlns:") } else attrs
        return event(XmlPullParser.START_TAG, qName)
    }

    private fun endTag(): Int {
        pos += 2 // '</'
        val qName = readName()
        skipSpace()
        if (xml.getOrNull(pos) != '>') fail("bad end tag </$qName>")
        pos++
        if (open.lastOrNull() != qName) fail("unexpected </$qName>")
        depth = open.size
        leaveAfterEnd = true
        return event(XmlPullParser.END_TAG, qName)
    }

    private fun readName(): String {
        val start = pos
        while (pos < xml.length && !xml[pos].isWhitespace() && xml[pos] !in "/>=") pos++
        if (pos == start) fail("missing name")
        return xml.substring(start, pos)
    }

    private fun skipSpace() {
        while (pos < xml.length && xml[pos].isWhitespace()) pos++
    }

    private fun skipPast(end: String) {
        val at = xml.indexOf(end, pos).takeIf { it >= 0 } ?: fail("missing $end")
        pos = at + end.length
    }

    /** `<!DOCTYPE …>`, possibly with an internal subset in brackets. */
    private fun skipDoctype() {
        var brackets = 0
        while (pos < xml.length) {
            when (xml[pos]) {
                '[' -> brackets++
                ']' -> brackets--
                '>' -> if (brackets <= 0) {
                    pos++
                    return
                }
            }
            pos++
        }
        fail("unterminated DOCTYPE")
    }

    private fun fail(message: String): Nothing = throw XmlParseException("$message at $pos")

    companion object {
        private fun localName(qName: String) = qName.substringAfter(':')

        /** The predefined entities and character references; any other `&…;` stays as it is. */
        fun decodeEntities(raw: String): String {
            if ('&' !in raw) return raw
            val out = StringBuilder(raw.length)
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                val semi = if (c == '&') raw.indexOf(';', i) else -1
                if (semi < 0 || semi - i > 10) {
                    out.append(c)
                    i++
                    continue
                }
                val entity = raw.substring(i + 1, semi)
                val decoded = when {
                    entity == "lt" -> "<"
                    entity == "gt" -> ">"
                    entity == "amp" -> "&"
                    entity == "quot" -> "\""
                    entity == "apos" -> "'"
                    entity.startsWith("#x") || entity.startsWith("#X") -> entity.substring(2).toIntOrNull(16)?.let(::codePoint)
                    entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let(::codePoint)
                    else -> null
                }
                if (decoded == null) {
                    out.append(c)
                    i++
                } else {
                    out.append(decoded)
                    i = semi + 1
                }
            }
            return out.toString()
        }

        private fun codePoint(cp: Int): String? = when {
            cp < 0 || cp > 0x10FFFF -> null
            cp < 0x10000 -> cp.toChar().toString()
            else -> {
                val v = cp - 0x10000
                charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
            }
        }
    }
}
