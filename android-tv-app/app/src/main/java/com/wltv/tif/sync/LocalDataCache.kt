package com.wltv.tif.sync

import android.content.Context
import com.wltv.tif.bridge.EpgBundle
import com.wltv.tif.bridge.EpgProgram
import com.wltv.tif.bridge.WltvChannel
import com.wltv.tif.bridge.WltvList
import com.wltv.tif.ui.UnifiedChannel
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object LocalDataCache {
    private const val FILE_LISTS = "cache_lists.json"
    private const val FILE_CHANNELS = "cache_channels.json"
    private const val FILE_EPG = "cache_epg.json"

    fun isCacheFresh(context: Context, maxAgeHours: Int = 6): Boolean {
        val f1 = File(context.filesDir, FILE_CHANNELS)
        val f2 = File(context.filesDir, FILE_EPG)
        if (!f1.exists() || !f2.exists()) return false
        val ageMs = System.currentTimeMillis() - minOf(f1.lastModified(), f2.lastModified())
        return ageMs in 0..(maxAgeHours * 3600_000L)
    }

    fun saveLists(context: Context, lists: List<WltvList>) {
        runCatching {
            val arr = JSONArray()
            for (l in lists) {
                arr.put(JSONObject().apply {
                    put("id", l.id)
                    put("name", l.name)
                    put("type", l.type)
                    put("url", l.url)
                    put("epg", l.epg)
                })
            }
            File(context.filesDir, FILE_LISTS).writeText(arr.toString())
        }
    }

    fun loadLists(context: Context): List<WltvList> {
        val f = File(context.filesDir, FILE_LISTS)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(WltvList(o.optString("id"), o.optString("name"), o.optString("type"), o.optString("url"), o.optString("epg")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveChannels(context: Context, items: List<UnifiedChannel>) {
        runCatching {
            val arr = JSONArray()
            for (u in items) {
                val c = u.channel
                arr.put(JSONObject().apply {
                    put("listId", u.listId)
                    put("listName", u.listName)
                    put("name", c.name)
                    put("tvgId", c.tvgId)
                    put("tvgLogo", c.tvgLogo)
                    put("tvgChNo", c.tvgChNo)
                    put("group", c.group)
                    put("broadcaster", c.broadcaster)
                    put("channel", c.channel)
                    put("listNameParam", c.listName)
                    put("groupId", c.groupId)
                    put("channelId", c.channelId)
                })
            }
            File(context.filesDir, FILE_CHANNELS).writeText(arr.toString())
        }
    }

    fun loadChannels(context: Context): List<UnifiedChannel> {
        val f = File(context.filesDir, FILE_CHANNELS)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        UnifiedChannel(
                            listId = o.optString("listId"),
                            listName = o.optString("listName"),
                            channel = WltvChannel(
                                name = o.optString("name"),
                                tvgId = o.optString("tvgId"),
                                tvgLogo = o.optString("tvgLogo"),
                                tvgChNo = o.optString("tvgChNo"),
                                group = o.optString("group"),
                                broadcaster = o.optString("broadcaster"),
                                channel = o.optString("channel"),
                                listName = o.optString("listNameParam"),
                                groupId = o.optString("groupId"),
                                channelId = o.optString("channelId")
                            )
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveEpg(context: Context, bundle: EpgBundle) {
        runCatching {
            val root = JSONObject()
            val iconsObj = JSONObject()
            for ((k, v) in bundle.icons) iconsObj.put(k, v)
            val progsObj = JSONObject()
            for ((k, list) in bundle.programs) {
                val arr = JSONArray()
                for (p in list) {
                    arr.put(JSONObject().apply {
                        put("title", p.title)
                        put("desc", p.desc)
                        put("icon", p.icon)
                        put("startMs", p.startMs)
                        put("stopMs", p.stopMs)
                    })
                }
                progsObj.put(k, arr)
            }
            root.put("icons", iconsObj)
            root.put("programs", progsObj)
            File(context.filesDir, FILE_EPG).writeText(root.toString())
        }
    }

    fun loadEpg(context: Context): EpgBundle? {
        val f = File(context.filesDir, FILE_EPG)
        if (!f.exists()) return null
        return runCatching {
            val root = JSONObject(f.readText())
            val iconsObj = root.optJSONObject("icons")
            val icons = buildMap {
                if (iconsObj != null) {
                    val keys = iconsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        put(k, iconsObj.optString(k))
                    }
                }
            }
            val progsObj = root.optJSONObject("programs")
            val programs = buildMap {
                if (progsObj != null) {
                    val keys = progsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val arr = progsObj.getJSONArray(k)
                        put(k, buildList {
                            for (i in 0 until arr.length()) {
                                val p = arr.getJSONObject(i)
                                add(EpgProgram(p.optString("title"), p.optString("desc"), p.optLong("startMs"), p.optLong("stopMs"), p.optString("icon")))
                            }
                        })
                    }
                }
            }
            EpgBundle(icons, programs)
        }.getOrNull()
    }
}
