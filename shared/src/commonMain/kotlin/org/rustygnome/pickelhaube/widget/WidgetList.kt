package org.rustygnome.pickelhaube.widget

import org.rustygnome.pickelhaube.data.readEach
import org.rustygnome.pickelhaube.json.JSONArray
import org.rustygnome.pickelhaube.json.JSONObject

/** A number offered by a dial widget, with whose number it is. */
data class WidgetEntry(val name: String, val number: String)

/**
 * What a dial widget offers: its [title] (blank: the app's name) and its [entries], in their order;
 * [transparent]: without its blue frame, showing the wallpaper.
 */
data class WidgetList(
    val title: String = "",
    val entries: List<WidgetEntry> = emptyList(),
    val transparent: Boolean = false,
) {

    /** Without the entry at [index]. */
    fun without(index: Int): WidgetList = copy(entries = entries.filterIndexed { i, _ -> i != index })

    /** With the entry at [index] moved up ([by] -1) or down (+1); unchanged at either end. */
    fun moved(index: Int, by: Int): WidgetList {
        val to = index + by
        if (index !in entries.indices || to !in entries.indices) return this
        return copy(entries = entries.toMutableList().apply { add(to, removeAt(index)) })
    }

    /** With [entry] added at the end – unless its number is there already: once only, the first place kept. */
    fun plus(entry: WidgetEntry): WidgetList =
        if (entries.any { it.number == entry.number }) this else copy(entries = entries + entry)

    fun toJson(): String = JSONObject()
        .put("title", title)
        .put("transparent", transparent)
        .put("entries", JSONArray().also { array -> entries.forEach { array.put(JSONObject().put("name", it.name).put("number", it.number)) } })
        .toString()

    companion object {
        fun fromJson(json: String): WidgetList = runCatching {
            val o = JSONObject(json)
            val array = o.optJSONArray("entries") ?: JSONArray()
            WidgetList(
                o.optString("title"),
                // One entry that cannot be read is left out, not the whole list.
                array.readEach { WidgetEntry(it.optString("name"), it.getString("number")) },
                o.optBoolean("transparent"),
            )
        }.getOrDefault(WidgetList())
    }
}
