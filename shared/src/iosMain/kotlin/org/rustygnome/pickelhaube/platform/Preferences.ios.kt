package org.rustygnome.pickelhaube.platform

import platform.Foundation.NSNumber
import platform.Foundation.NSUserDefaults

/** NSUserDefaults of suite [name] (the app's own, not shared with other apps). */
class IosPreferences(name: String) : Preferences {
    private val defaults = NSUserDefaults(suiteName = name)

    override fun getString(key: String, default: String?): String? = defaults.stringForKey(key) ?: default
    override fun getBoolean(key: String, default: Boolean): Boolean =
        if (contains(key)) defaults.boolForKey(key) else default
    override fun getInt(key: String, default: Int): Int = if (contains(key)) defaults.integerForKey(key).toInt() else default
    override fun getLong(key: String, default: Long): Long = if (contains(key)) defaults.integerForKey(key) else default
    override fun contains(key: String): Boolean = defaults.objectForKey(key) != null

    override val keys: Set<String>
        get() = defaults.dictionaryRepresentation().keys.mapNotNull { it as? String }.filter { contains(it) }.toSet()

    override fun edit(change: Preferences.Editor.() -> Unit) {
        object : Preferences.Editor {
            override fun putString(key: String, value: String?) {
                if (value == null) defaults.removeObjectForKey(key) else defaults.setObject(value, key)
            }
            override fun putBoolean(key: String, value: Boolean) = defaults.setBool(value, key)
            override fun putInt(key: String, value: Int) = defaults.setInteger(value.toLong(), key)
            override fun putLong(key: String, value: Long) = defaults.setInteger(value, key)
            override fun remove(key: String) = defaults.removeObjectForKey(key)
        }.change()
    }

}
