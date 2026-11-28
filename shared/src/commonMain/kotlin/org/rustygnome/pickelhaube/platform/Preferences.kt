package org.rustygnome.pickelhaube.platform

/**
 * Small values kept across starts – as Android's SharedPreferences, whose API this is a part of
 * (on iOS: NSUserDefaults).
 */
interface Preferences {
    fun getString(key: String, default: String?): String?
    fun getBoolean(key: String, default: Boolean): Boolean
    fun getInt(key: String, default: Int): Int
    fun getLong(key: String, default: Long): Long
    fun contains(key: String): Boolean

    /** All keys there are. */
    val keys: Set<String>

    /** Changes values, all at once. */
    fun edit(change: Editor.() -> Unit)

    interface Editor {
        fun putString(key: String, value: String?)
        fun putBoolean(key: String, value: Boolean)
        fun putInt(key: String, value: Int)
        fun putLong(key: String, value: Long)
        fun remove(key: String)
    }
}

/** Preferences kept in memory only – for tests. */
class MemoryPreferences : Preferences {
    private val values = LinkedHashMap<String, Any>()

    override fun getString(key: String, default: String?) = values[key] as? String ?: default
    override fun getBoolean(key: String, default: Boolean) = values[key] as? Boolean ?: default
    override fun getInt(key: String, default: Int) = values[key] as? Int ?: default
    override fun getLong(key: String, default: Long) = values[key] as? Long ?: default
    override fun contains(key: String) = key in values
    override val keys: Set<String> get() = values.keys.toSet()

    override fun edit(change: Preferences.Editor.() -> Unit) {
        object : Preferences.Editor {
            override fun putString(key: String, value: String?) {
                if (value == null) values.remove(key) else values[key] = value
            }
            override fun putBoolean(key: String, value: Boolean) { values[key] = value }
            override fun putInt(key: String, value: Int) { values[key] = value }
            override fun putLong(key: String, value: Long) { values[key] = value }
            override fun remove(key: String) { values.remove(key) }
        }.change()
    }
}
