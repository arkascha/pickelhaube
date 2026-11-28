package org.rustygnome.pickelhaube.platform

import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

/** Android's own XmlPull parser. */
actual fun newXmlPullParser(xml: String, namespaceAware: Boolean): XmlPullParser {
    val factory = XmlPullParserFactory.newInstance()
    factory.isNamespaceAware = namespaceAware
    val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
    return object : XmlPullParser {
        override val eventType: Int get() = parser.eventType
        override val name: String get() = parser.name.orEmpty()
        override val text: String get() = parser.text.orEmpty()
        override val depth: Int get() = parser.depth
        override fun next(): Int = parser.next()
        override fun getAttributeValue(namespace: String?, name: String): String? = parser.getAttributeValue(namespace, name)
        override val attributeCount: Int get() = parser.attributeCount
        override fun getAttributeName(index: Int): String = parser.getAttributeName(index)
        override fun getAttributeValue(index: Int): String = parser.getAttributeValue(index)
    }
}
