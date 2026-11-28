package org.rustygnome.pickelhaube.widget

import android.content.Context
import androidx.core.content.edit

/**
 * The lists of the dial widgets placed, one per widget id. Kept apart from the settings: widget ids
 * belong to this phone's home screen, so they are neither exported nor taken to another phone.
 */
object WidgetLists {

    private fun prefs(context: Context) = context.getSharedPreferences("pickelhaube_widgets", Context.MODE_PRIVATE)

    fun get(context: Context, id: Int): WidgetList =
        prefs(context).getString(id.toString(), null)?.let(WidgetList::fromJson) ?: WidgetList()

    fun set(context: Context, id: Int, list: WidgetList) = prefs(context).edit { putString(id.toString(), list.toJson()) }

    fun remove(context: Context, id: Int) = prefs(context).edit { remove(id.toString()) }
}
