package com.wltv.tif.sync

import android.content.Context
import com.wltv.tif.bridge.WltvChannel
import com.wltv.tif.bridge.WltvList
import com.wltv.tif.ui.AppLang
import org.json.JSONArray
import java.util.Locale

enum class HomeChannelMode {
    TOP_N,
    ALL,
    FAVORITES
}

data class HomeListConfig(
    val enabled: Boolean = false,
    val mode: HomeChannelMode = HomeChannelMode.TOP_N,
    val topN: Int = 15
)

object OrderStore {
    private const val PREFS_NAME = "wltv_custom_order"
    private const val KEY_LIST_ORDER = "list_order"
    private const val KEY_CHANNEL_ORDER = "channel_order"
    private const val KEY_ENABLED_LISTS = "enabled_lists"
    private const val KEY_LAST_CHANNEL = "last_channel_key"
    private const val KEY_AUTO_HIDE_BROKEN = "auto_hide_broken"
    private const val KEY_SUBTITLES_ENABLED = "subtitles_enabled"
    private const val KEY_SUBTITLE_LANG = "subtitle_lang"
    private const val KEY_APP_LANGUAGE = "app_language"
    private const val KEY_HOME_FAVORITES_ENABLED = "home_favorites_enabled"

    fun getAppLanguage(context: Context): AppLang {
        val defaultLang = if (Locale.getDefault().language.equals("it", ignoreCase = true)) {
            AppLang.IT.name
        } else {
            AppLang.EN.name
        }
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_APP_LANGUAGE, defaultLang)
        return runCatching { AppLang.valueOf(saved ?: defaultLang) }.getOrDefault(AppLang.EN)
    }

    fun setAppLanguage(context: Context, lang: AppLang) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APP_LANGUAGE, lang.name)
            .apply()
    }

    fun getSubtitleLanguage(context: Context): String {
        val defaultSub = if (Locale.getDefault().language.equals("it", ignoreCase = true)) "it" else "auto"
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SUBTITLE_LANG, defaultSub) ?: defaultSub
    }

    fun setSubtitleLanguage(context: Context, lang: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUBTITLE_LANG, lang)
            .apply()
    }

    fun isSubtitlesEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SUBTITLES_ENABLED, false)
    }

    fun setSubtitlesEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SUBTITLES_ENABLED, enabled)
            .apply()
    }

    fun isHomeFavoritesEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HOME_FAVORITES_ENABLED, false)
    }

    fun setHomeFavoritesEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HOME_FAVORITES_ENABLED, enabled)
            .apply()
    }

    fun getHomeListConfig(context: Context, listId: String): HomeListConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("home_list_enabled_$listId", false)
        val modeName = prefs.getString("home_list_mode_$listId", HomeChannelMode.TOP_N.name)
        val mode = runCatching { HomeChannelMode.valueOf(modeName ?: HomeChannelMode.TOP_N.name) }
            .getOrDefault(HomeChannelMode.TOP_N)
        val topN = prefs.getInt("home_list_topn_$listId", 15).coerceAtLeast(1)
        return HomeListConfig(enabled = enabled, mode = mode, topN = topN)
    }

    fun setHomeListConfig(context: Context, listId: String, config: HomeListConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("home_list_enabled_$listId", config.enabled)
            .putString("home_list_mode_$listId", config.mode.name)
            .putInt("home_list_topn_$listId", config.topN.coerceAtLeast(1))
            .apply()
    }

    fun isAutoHideBrokenEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_HIDE_BROKEN, true)
    }

    fun setAutoHideBrokenEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_HIDE_BROKEN, enabled)
            .apply()
    }

    fun getLastChannelKey(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_CHANNEL, null)
    }

    fun saveLastChannelKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_CHANNEL, key)
            .apply()
    }

    fun applyListOrder(context: Context, lists: List<WltvList>): List<WltvList> {
        val order = loadStringList(context, KEY_LIST_ORDER)
        if (order.isEmpty()) return lists
        val rank = order.withIndex().associate { it.value to it.index }
        return lists.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
    }

    fun saveListOrder(context: Context, lists: List<WltvList>) {
        saveStringList(context, KEY_LIST_ORDER, lists.map { it.id })
    }

    fun getEnabledListIds(context: Context, allLists: List<WltvList>): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_ENABLED_LISTS, null)
        return saved ?: allLists.map { it.id }.toSet()
    }

    fun saveEnabledListIds(context: Context, ids: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_ENABLED_LISTS, ids)
            .apply()
    }

    fun applyChannelOrder(context: Context, channels: List<WltvChannel>): List<WltvChannel> {
        val order = loadStringList(context, KEY_CHANNEL_ORDER)
        if (order.isEmpty()) return channels
        val rank = order.withIndex().associate { it.value to it.index }
        return channels.sortedBy { rank[FavoritesStore.keyFor(it)] ?: Int.MAX_VALUE }
    }

    fun saveChannelOrder(context: Context, channels: List<WltvChannel>) {
        saveStringList(context, KEY_CHANNEL_ORDER, channels.map { FavoritesStore.keyFor(it) })
    }

    private fun loadStringList(context: Context, key: String): List<String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) add(arr.getString(i))
            }
        }.getOrDefault(emptyList())
    }

    private fun saveStringList(context: Context, key: String, items: List<String>) {
        val arr = JSONArray(items)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, arr.toString())
            .apply()
    }
}
