package org.rustygnome.pickelhaube.platform

/**
 * An XML element read into memory, to change a document and write it again (a phone book entry):
 * its [name] as written (with prefix), its [attributes] in their order, and its [children] – elements
 * and texts. Comments and processing instructions are not kept.
 */
class XmlElement(val name: String) {
    val attributes: MutableList<Pair<String, String>> = mutableListOf()
    val children: MutableList<Any> = mutableListOf()

    fun getAttribute(name: String): String = attributes.firstOrNull { it.first == name }?.second.orEmpty()

    fun setAttribute(name: String, value: String) {
        val i = attributes.indexOfFirst { it.first == name }
        if (i >= 0) attributes[i] = name to value else attributes += name to value
    }

    fun removeAttribute(name: String) {
        attributes.removeAll { it.first == name }
    }

    /** All text within, as DOM's textContent. */
    val textContent: String
        get() = buildString { appendText(this) }

    private fun appendText(out: StringBuilder) {
        children.forEach { if (it is XmlElement) it.appendText(out) else out.append(it as String) }
    }

    /** All elements [name] within, in document order (as DOM's getElementsByTagName). */
    fun elements(name: String): List<XmlElement> = buildList { collect(name, this) }

    private fun collect(name: String, into: MutableList<XmlElement>) {
        children.forEach { if (it is XmlElement) {
            if (it.name == name) into += it
            it.collect(name, into)
        } }
    }

    /** The element written as XML (without declaration). */
    override fun toString(): String = buildString { write(this) }

    private fun write(out: StringBuilder) {
        out.append('<').append(name)
        attributes.forEach { (n, v) -> out.append(' ').append(n).append("=\"").append(escape(v, attribute = true)).append('"') }
        if (children.isEmpty()) {
            out.append("/>")
            return
        }
        out.append('>')
        children.forEach { if (it is XmlElement) it.write(out) else out.append(escape(it as String, attribute = false)) }
        out.append("</").append(name).append('>')
    }

    companion object {
        /** The root element of [xml]. */
        fun parse(xml: String): XmlElement {
            val parser = newXmlPullParser(xml)
            val stack = ArrayList<XmlElement>()
            var root: XmlElement? = null
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> {
                        val element = XmlElement(parser.name)
                        for (i in 0 until parser.attributeCount) element.attributes += parser.getAttributeName(i) to parser.getAttributeValue(i)
                        stack.lastOrNull()?.children?.add(element) ?: run { root = element }
                        stack += element
                    }
                    XmlPullParser.END_TAG -> stack.removeAt(stack.lastIndex)
                    XmlPullParser.TEXT -> stack.lastOrNull()?.children?.add(parser.text)
                }
            }
            return root ?: throw XmlParseException("No element")
        }

        /** [root] as a document, with an XML declaration. */
        fun document(root: XmlElement): String = "<?xml version=\"1.0\" encoding=\"utf-8\"?>$root"

        private fun escape(value: String, attribute: Boolean): String = buildString {
            value.forEach { c ->
                when {
                    c == '&' -> append("&amp;")
                    c == '<' -> append("&lt;")
                    c == '>' && !attribute -> append("&gt;")
                    c == '"' && attribute -> append("&quot;")
                    else -> append(c)
                }
            }
        }
    }
}
