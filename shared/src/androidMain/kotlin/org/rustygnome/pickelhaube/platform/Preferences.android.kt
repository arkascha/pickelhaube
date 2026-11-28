package org.rustygnome.pickelhaube.platform

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** The app's SharedPreferences [name]. */
class AndroidPreferences(context: Context, name: String) : Preferences {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)

    override fun getString(key: String, default: String?): String? = prefs.getString(key, default)
    override fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
    override fun getInt(key: String, default: Int) = prefs.getInt(key, default)
    override fun getLong(key: String, default: Long) = prefs.getLong(key, default)
    override fun contains(key: String) = prefs.contains(key)
    override val keys: Set<String> get() = prefs.all.keys

    override fun edit(change: Preferences.Editor.() -> Unit) = prefs.edit {
        val editor = this
        object : Preferences.Editor {
            override fun putString(key: String, value: String?) { editor.putString(key, value) }
            override fun putBoolean(key: String, value: Boolean) { editor.putBoolean(key, value) }
            override fun putInt(key: String, value: Int) { editor.putInt(key, value) }
            override fun putLong(key: String, value: Long) { editor.putLong(key, value) }
            override fun remove(key: String) { editor.remove(key) }
        }.change()
    }
}
