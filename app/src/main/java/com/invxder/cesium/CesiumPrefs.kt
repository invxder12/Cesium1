package com.invxder.cesium

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class SearchEngine(val title: String) {
    GOOGLE("Google"),
    DUCKDUCKGO("DuckDuckGo"),
    BRAVE("Brave Search"),
    YANDEX("Яндекс"),
    CUSTOM("Custom Search")
}

enum class WallpaperPreset(val title: String) {
    SAPPHIRE("Sapphire"),
    SUNSET("Sunset"),
    EMERALD("Emerald"),
    OBSIDIAN("Obsidian"),
    AURORA("Aurora")
}

enum class AppIconOption(val title: String, val aliasClassName: String) {
    SAPPHIRE("Sapphire", "com.invxder.cesium.MainActivitySapphire"),
    SUNSET("Sunset", "com.invxder.cesium.MainActivitySunset"),
    EMERALD("Emerald", "com.invxder.cesium.MainActivityEmerald"),
    OBSIDIAN("Obsidian", "com.invxder.cesium.MainActivityObsidian"),
    AURORA("Aurora", "com.invxder.cesium.MainActivityAurora")
}

class CesiumPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("cesium_settings", Context.MODE_PRIVATE)

    var appLanguage: AppLanguage
        get() = runCatching {
            AppLanguage.valueOf(prefs.getString("app_language", AppLanguage.ENGLISH.name)!!)
        }.getOrDefault(AppLanguage.ENGLISH)
        set(value) = prefs.edit().putString("app_language", value.name).apply()

    var appIcon: AppIconOption
        get() = runCatching {
            AppIconOption.valueOf(prefs.getString("app_icon", AppIconOption.SAPPHIRE.name)!!)
        }.getOrDefault(AppIconOption.SAPPHIRE)
        set(value) = prefs.edit().putString("app_icon", value.name).apply()

    var showHomeShortcuts: Boolean
        get() = prefs.getBoolean("show_home_shortcuts", true)
        set(value) = prefs.edit().putBoolean("show_home_shortcuts", value).apply()

    var homeShortcuts: List<HomeShortcut>
        get() = deserializeShortcuts(prefs.getString("home_shortcuts_json", null))
        set(value) = prefs.edit().putString("home_shortcuts_json", serializeShortcuts(value)).apply()

    var ecoMode: Boolean
        get() = prefs.getBoolean("eco_mode", false)
        set(value) = prefs.edit().putBoolean("eco_mode", value).apply()

    var searchEngine: SearchEngine
        get() = runCatching {
            SearchEngine.valueOf(prefs.getString("search_engine", SearchEngine.GOOGLE.name)!!)
        }.getOrDefault(SearchEngine.GOOGLE)
        set(value) = prefs.edit().putString("search_engine", value.name).apply()

    var customSearchUrl: String
        get() = prefs.getString("custom_search_url", "") ?: ""
        set(value) = prefs.edit().putString("custom_search_url", value).apply()

    var wallpaperPreset: WallpaperPreset
        get() = runCatching {
            WallpaperPreset.valueOf(prefs.getString("wallpaper_preset", WallpaperPreset.SAPPHIRE.name)!!)
        }.getOrDefault(WallpaperPreset.SAPPHIRE)
        set(value) = prefs.edit().putString("wallpaper_preset", value.name).apply()

    var customWallpaperUri: String?
        get() = prefs.getString("custom_wallpaper_uri", null)
        set(value) = prefs.edit().putString("custom_wallpaper_uri", value).apply()

    var savedSearchBarY: Float
        get() = prefs.getFloat("search_bar_y", -1f)
        set(value) = prefs.edit().putFloat("search_bar_y", value).apply()

    var showClockWidget: Boolean
        get() = prefs.getBoolean("widget_clock_on", false)
        set(value) = prefs.edit().putBoolean("widget_clock_on", value).apply()
    var clockWidgetY: Float
        get() = prefs.getFloat("widget_clock_y", -1f)
        set(value) = prefs.edit().putFloat("widget_clock_y", value).apply()

    var showWeatherWidget: Boolean
        get() = prefs.getBoolean("widget_weather_on", false)
        set(value) = prefs.edit().putBoolean("widget_weather_on", value).apply()
    var weatherWidgetY: Float
        get() = prefs.getFloat("widget_weather_y", -1f)
        set(value) = prefs.edit().putFloat("widget_weather_y", value).apply()

    var showPrivacyWidget: Boolean
        get() = prefs.getBoolean("widget_privacy_on", false)
        set(value) = prefs.edit().putBoolean("widget_privacy_on", value).apply()
    var privacyWidgetY: Float
        get() = prefs.getFloat("widget_privacy_y", -1f)
        set(value) = prefs.edit().putFloat("widget_privacy_y", value).apply()

    var blockedTrackersCount: Int
        get() = prefs.getInt("blocked_trackers_count", 0)
        set(value) = prefs.edit().putInt("blocked_trackers_count", value).apply()

    var blockTrackersAndAds: Boolean
        get() = prefs.getBoolean("sec_block_ads", true)
        set(value) = prefs.edit().putBoolean("sec_block_ads", value).apply()
    var blockCryptominers: Boolean
        get() = prefs.getBoolean("sec_block_miners", true)
        set(value) = prefs.edit().putBoolean("sec_block_miners", value).apply()
    var blockFingerprinting: Boolean
        get() = prefs.getBoolean("sec_block_fp", true)
        set(value) = prefs.edit().putBoolean("sec_block_fp", value).apply()
    var httpsOnlyMode: Boolean
        get() = prefs.getBoolean("sec_https_only", true)
        set(value) = prefs.edit().putBoolean("sec_https_only", value).apply()

    var installedExtensions: Set<String>
        get() = prefs.getStringSet("installed_extensions", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("installed_extensions", value).apply()

    @Synchronized
    fun loadHistory(): List<HistoryEntry> {
        val raw = prefs.getString("browsing_history_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<HistoryEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    HistoryEntry(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.optString("title", ""),
                        url = obj.getString("url"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveHistory(entries: List<HistoryEntry>) {
        val arr = JSONArray()
        entries.take(250).forEach { entry ->
            arr.put(JSONObject().apply {
                put("id", entry.id)
                put("title", entry.title)
                put("url", entry.url)
                put("timestamp", entry.timestamp)
            })
        }
        prefs.edit().putString("browsing_history_json", arr.toString()).apply()
    }

    @Synchronized
    fun recordHistoryVisit(url: String, title: String? = null): List<HistoryEntry> {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() ||
            cleanUrl == "about:blank" ||
            cleanUrl.startsWith("about:", true) ||
            cleanUrl.startsWith("moz-extension://", true) ||
            cleanUrl.startsWith("data:", true) ||
            cleanUrl.startsWith("blob:", true)
        ) {
            return loadHistory()
        }
        val current = loadHistory().toMutableList()
        val existingIdx = current.indexOfFirst { it.url == cleanUrl }
        val resolvedTitle = when {
            !title.isNullOrBlank() && title != "Cesium" -> title.trim()
            existingIdx >= 0 && current[existingIdx].title.isNotBlank() -> current[existingIdx].title
            else -> cleanUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
        }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        }
        current.add(
            0,
            HistoryEntry(
                title = resolvedTitle,
                url = cleanUrl,
                timestamp = System.currentTimeMillis()
            )
        )
        val trimmed = current.take(250)
        saveHistory(trimmed)
        return trimmed
    }

    fun buildSearchUrl(query: String): String {
        val builder = Uri.Builder().scheme("https")
        return when (searchEngine) {
            SearchEngine.GOOGLE -> builder.authority("https://google.com").appendPath("search").appendQueryParameter("q", query).build().toString()
            SearchEngine.DUCKDUCKGO -> builder.authority("duckduckgo.com").appendQueryParameter("q", query).build().toString()
            SearchEngine.BRAVE -> builder.authority("https://brave.com").appendPath("search").appendQueryParameter("q", query).build().toString()
            SearchEngine.YANDEX -> builder.authority("ya.ru").appendPath("search").appendQueryParameter("text", query).build().toString()
            SearchEngine.CUSTOM -> {
                val raw = customSearchUrl.trim()
                val encoded = Uri.encode(query)
                if (raw.isEmpty()) builder.authority("https://google.com").appendPath("search").appendQueryParameter("q", query).build().toString()
                else if (raw.contains("%s")) raw.replace("%s", encoded) else raw + encoded
            }
        }
    }

    companion object {
        fun applyAppIcon(context: Context, selected: AppIconOption) {
            val pm = context.packageManager
            val pkg = context.packageName

            // Сначала выключаем старые алиасы, чтобы ни на секунду не было 2 активных иконок (фикс Duplicate Detected)
            AppIconOption.entries.forEach { option ->
                if (option != selected) {
                    val comp = ComponentName(pkg, option.aliasClassName)
                    if (pm.getComponentEnabledSetting(comp) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                        pm.setComponentEnabledSetting(
                            comp,
                                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
            }
            val targetComp = ComponentName(pkg, selected.aliasClassName)
            if (pm.getComponentEnabledSetting(targetComp) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(
                    targetComp,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}