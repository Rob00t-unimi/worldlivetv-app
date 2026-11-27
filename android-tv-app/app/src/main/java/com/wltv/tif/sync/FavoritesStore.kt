package com.wltv.tif.sync

import android.content.Context
import com.wltv.tif.bridge.EpgProgram
import com.wltv.tif.bridge.WltvChannel
import org.json.JSONArray
import org.json.JSONObject

object FavoritesStore {
    private const val PREFS_NAME = "wltv_favorites"
    private const val KEY_FAVORITES = "favorites_json"

    fun keyFor(ch: WltvChannel): String = "${ch.broadcaster}|${ch.channel}|${ch.channelId}"

    fun getFavorites(context: Context): List<WltvChannel> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAVORITES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        WltvChannel(
                            name = o.optString("name"),
                            tvgId = o.optString("tvgId"),
                            tvgLogo = o.optString("tvgLogo"),
                            tvgChNo = o.optString("tvgChNo"),
                            group = o.optString("group"),
                            broadcaster = o.optString("broadcaster"),
                            channel = o.optString("channel"),
                            listName = o.optString("listName"),
                            groupId = o.optString("groupId"),
                            channelId = o.optString("channelId")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isFavorite(context: Context, ch: WltvChannel): Boolean {
        val k = keyFor(ch)
        return getFavorites(context).any { keyFor(it) == k }
    }

    fun toggleFavorite(context: Context, ch: WltvChannel): Boolean {
        val current = getFavorites(context).toMutableList()
        val k = keyFor(ch)
        val existingIdx = current.indexOfFirst { keyFor(it) == k }
        val nowFav = if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            false
        } else {
            current.add(ch)
            true
        }
        save(context, current)
        return nowFav
    }

    private fun save(context: Context, items: List<WltvChannel>) {
        val arr = JSONArray()
        for (ch in items) {
            arr.put(JSONObject().apply {
                put("name", ch.name)
                put("tvgId", ch.tvgId)
                put("tvgLogo", ch.tvgLogo)
                put("tvgChNo", ch.tvgChNo)
                put("group", ch.group)
                put("broadcaster", ch.broadcaster)
                put("channel", ch.channel)
                put("listName", ch.listName)
                put("groupId", ch.groupId)
                put("channelId", ch.channelId)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAVORITES, arr.toString())
            .apply()
    }
}

object PlayerSession {
    var channels: List<WltvChannel> = emptyList()
    var epgMap: Map<String, List<EpgProgram>> = emptyMap()
    var currentIndex: Int = 0
}
