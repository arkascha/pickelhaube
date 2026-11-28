package org.rustygnome.pickelhaube.platform

/** The app's own parser: iOS has no pull parser (NSXMLParser pushes its events). */
actual fun newXmlPullParser(xml: String, namespaceAware: Boolean): XmlPullParser = MiniXmlPullParser(xml, namespaceAware)
