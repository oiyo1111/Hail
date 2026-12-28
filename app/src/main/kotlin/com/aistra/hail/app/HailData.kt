package com.aistra.hail.app

import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.aistra.hail.BuildConfig
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.R
import com.aistra.hail.utils.HFiles
import org.json.JSONArray
import org.json.JSONObject

object HailData {
    const val URL_GITHUB = "https://github.com/aistra0528/Hail"
    const val URL_README = "$URL_GITHUB#readme"
    const val VERSION = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    private const val KEY_ID = "id"
    const val KEY_TAG = "tag"
    private const val KEY_TAGS = "tags"
    private const val KEY_PINNED = "pinned"
    private const val KEY_WHITELISTED = "whitelisted"
    const val KEY_PACKAGE = "package"
    const val KEY_FROZEN = "frozen"
    private const val SORT_BY = "sort_by"
    const val SORT_NAME = "name"
    const val SORT_INSTALL = "install"
    const val SORT_UPDATE = "update"
    const val FILTER_USER_APPS = "filter_user_apps"
    const val FILTER_SYSTEM_APPS = "filter_system_apps"
    const val FILTER_FROZEN_APPS = "filter_frozen_apps"
    const val FILTER_UNFROZEN_APPS = "filter_unfrozen_apps"
    const val OWNER = "owner_"
    const val DHIZUKU = "dhizuku_"
    const val SU = "su_"
    const val JAILBREAK = "jailbreak_"
    const val SHIZUKU = "shizuku_"
    const val ISLAND = "island_"
    const val PRIVAPP = "privapp_"
    const val STOP = "stop"
    const val DISABLE = "disable"
    const val HIDE = "hide"
    const val SUSPEND = "suspend"
    const val WORKING_MODE = "working_mode"
    const val MODE_DEFAULT = "default"
    const val MODE_SHIZUKU_STOP = SHIZUKU + STOP
    const val MODE_SHIZUKU_DISABLE = SHIZUKU + DISABLE
    const val MODE_SHIZUKU_HIDE = SHIZUKU + HIDE
    const val MODE_SHIZUKU_SUSPEND = SHIZUKU + SUSPEND
    const val MODE_SU_STOP = SU + STOP
    const val MODE_SU_DISABLE = SU + DISABLE
    const val MODE_SU_HIDE = SU + HIDE
    const val MODE_SU_SUSPEND = SU + SUSPEND
    const val MODE_JAILBREAK_DISABLE = JAILBREAK + DISABLE
    const val MODE_DHIZUKU_HIDE = DHIZUKU + HIDE
    const val MODE_DHIZUKU_SUSPEND = DHIZUKU + SUSPEND
    const val MODE_OWNER_HIDE = OWNER + HIDE
    const val MODE_OWNER_SUSPEND = OWNER + SUSPEND
    const val MODE_ISLAND_HIDE = ISLAND + HIDE
    const val MODE_ISLAND_SUSPEND = ISLAND + SUSPEND
    const val MODE_PRIVAPP_STOP = PRIVAPP + STOP
    const val MODE_PRIVAPP_DISABLE = PRIVAPP + DISABLE
    val WORKING_MODE_VALUES = listOf(
        MODE_DEFAULT,
        MODE_SHIZUKU_STOP,
        MODE_SHIZUKU_DISABLE,
        MODE_SHIZUKU_HIDE,
        MODE_SHIZUKU_SUSPEND,
        MODE_SU_STOP,
        MODE_SU_DISABLE,
        MODE_SU_HIDE,
        MODE_SU_SUSPEND,
        MODE_JAILBREAK_DISABLE,
        MODE_DHIZUKU_HIDE,
        MODE_DHIZUKU_SUSPEND,
        MODE_OWNER_HIDE,
        MODE_OWNER_SUSPEND,
        MODE_ISLAND_HIDE,
        MODE_ISLAND_SUSPEND,
        MODE_PRIVAPP_STOP,
        MODE_PRIVAPP_DISABLE
    )
    const val BIOMETRIC_LOGIN = "biometric_login"
    const val APP_THEME = "app_theme"
    const val FOLLOW_SYSTEM = "follow_system"
    const val THEME_LIGHT = "theme_light"
    const val THEME_DARK = "theme_dark"
    val APP_THEME_VALUES = listOf(FOLLOW_SYSTEM, THEME_LIGHT, THEME_DARK)
    const val ICON_PACK = "icon_pack"
    const val GRAYSCALE_ICON = "grayscale_icon"
    const val COMPACT_ICON = "compact_icon"
    const val SYNTHESIZE_ADAPTIVE_ICONS = "synthesize_adaptive_icons"
    const val FUZZY_SEARCH = "fuzzy_search"
    const val NINE_KEY_SEARCH = "nine_key"
    const val TILE_ACTION = "tile_action"
    const val ACTION_NONE = "none"
    const val ACTION_FREEZE_ALL = "freeze_all"
    const val ACTION_UNFREEZE_ALL = "unfreeze_all"
    const val ACTION_FREEZE_NON_WHITELISTED = "freeze_non_whitelisted"
    const val ACTION_LOCK = "lock"
    const val ACTION_LOCK_FREEZE = "lock_freeze"
    val TILE_ACTION_VALUES =
        listOf(
            AUTO_FREEZE_AFTER_LOCK,
            ACTION_FREEZE_ALL,
            ACTION_UNFREEZE_ALL,
            ACTION_FREEZE_NON_WHITELISTED,
            ACTION_LOCK,
            ACTION_LOCK_FREEZE
        )
    const val AUTO_FREEZE_AFTER_LOCK = "auto_freeze_after_lock"
    const val AUTO_FREEZE_DELAY = "auto_freeze_delay_f"
    const val SKIP_WHILE_CHARGING = "skip_while_charging"
    const val SKIP_FOREGROUND_APP = "skip_foreground_app"
    const val SKIP_NOTIFYING_APP = "skip_notifying_app"
    const val DYNAMIC_SHORTCUT_ACTION = "dynamic_shortcut_action"
    val DYNAMIC_SHORTCUT_ACTIONS = listOf(
        ACTION_NONE,
        ACTION_FREEZE_ALL,
        ACTION_UNFREEZE_ALL,
        ACTION_FREEZE_NON_WHITELISTED,
        ACTION_LOCK,
        ACTION_LOCK_FREEZE
    )

    val sp = PreferenceManager.getDefaultSharedPreferences(app)
    val sortBy get() = sp.getString(SORT_BY, SORT_NAME)
    val filterUserApps get() = sp.getBoolean(FILTER_USER_APPS, true)
    val filterSystemApps get() = sp.getBoolean(FILTER_SYSTEM_APPS, false)
    val filterFrozenApps get() = sp.getBoolean(FILTER_FROZEN_APPS, true)
    val filterUnfrozenApps get() = sp.getBoolean(FILTER_UNFROZEN_APPS, true)
    val workingMode get() = sp.getString(WORKING_MODE, MODE_DEFAULT)!!
    val biometricLogin get() = sp.getBoolean(BIOMETRIC_LOGIN, false)
    val appTheme get() = sp.getString(APP_THEME, FOLLOW_SYSTEM)!!
    val iconPack get() = sp.getString(ICON_PACK, ACTION_NONE)!!
    val grayscaleIcon get() = sp.getBoolean(GRAYSCALE_ICON, true)
    val compactIcon get() = sp.getBoolean(COMPACT_ICON, false)
    val synthesizeAdaptiveIcons get() = sp.getBoolean(SYNTHESIZE_ADAPTIVE_ICONS, false)
    val fuzzySearch get() = sp.getBoolean(FUZZY_SEARCH, false)
    val nineKeySearch get() = sp.getBoolean(NINE_KEY_SEARCH, false)
    var tileAction: String
        get() = sp.getString(TILE_ACTION, AUTO_FREEZE_AFTER_LOCK)!!
        set(value) = sp.edit { putString(TILE_ACTION, value) }
    var autoFreezeAfterLock
        get() = sp.getBoolean(AUTO_FREEZE_AFTER_LOCK, false)
        set(value) = sp.edit { putBoolean(AUTO_FREEZE_AFTER_LOCK, value) }
    val autoFreezeDelay get() = sp.getFloat(AUTO_FREEZE_DELAY, 0f).toLong()
    val skipWhileCharging get() = sp.getBoolean(SKIP_WHILE_CHARGING, false)
    val skipForegroundApp get() = sp.getBoolean(SKIP_FOREGROUND_APP, false)
    val skipNotifyingApp get() = sp.getBoolean(SKIP_NOTIFYING_APP, false)
    val dynamicShortcutAction get() = sp.getString(DYNAMIC_SHORTCUT_ACTION, ACTION_NONE)!!

    private val dir = "${app.filesDir.path}/v1"
    private val appsPath = "$dir/apps.json"
    private val tagsPath = "$dir/tags.json"

    val checkedList: MutableList<AppInfo> by lazy {
        mutableListOf<AppInfo>().apply {
            runCatching {
                val json = JSONArray(HFiles.read(appsPath))
                for (i in 0 until json.length()) {
                    add(with(json.getJSONObject(i)) {
                        AppInfo(
                            packageName = getString(KEY_PACKAGE),
                            pinned = optBoolean(KEY_PINNED),
                            whitelisted = optBoolean(KEY_WHITELISTED),
                            tagIdList = optJSONArray(KEY_TAGS)?.let {
                                MutableList(it.length()) { index -> it.getInt(index) }
                            } ?: mutableListOf(optInt(KEY_TAG))
                        )
                    })
                }
            }
        }
    }

    fun isChecked(packageName: String): Boolean = checkedList.any { it.packageName == packageName }

    fun addCheckedApp(packageName: String, tagId: Int = 0, saveApps: Boolean = true) {
        checkedList.add(AppInfo(packageName, tagIdList = mutableListOf(tagId))); FrecencyManager.recordLaunch(packageName)
        if (saveApps) saveApps()
    }

    fun removeCheckedApp(packageName: String, saveApps: Boolean = true) {
        checkedList.removeAll { it.packageName == packageName }
        if (saveApps) saveApps()
    }

    fun saveApps() {
        if (!HFiles.exists(dir)) HFiles.createDirectories(dir)
        HFiles.write(appsPath, JSONArray().run {
            checkedList.forEach {
                put(
                    JSONObject()
                        .put(KEY_PACKAGE, it.packageName)
                        .put(KEY_PINNED, it.pinned)
                        .put(KEY_WHITELISTED, it.whitelisted)
                        .put(KEY_TAGS, JSONArray(it.tagIdList))
                )
            }
            toString()
        })
        writeAutoSnapshot()
    }

        const val TAG_DEFAULT = 0
    const val TAG_USER = -1
    const val TAG_SYSTEM = -2
    val tags: MutableList<Pair<String, Int>> by lazy {
        mutableListOf<Pair<String, Int>>().apply {
            runCatching {
                val json = JSONArray(HFiles.read(tagsPath))
                for (i in 0 until json.length()) {
                    add(with(json.getJSONObject(i)) { getString(KEY_TAG) to getInt(KEY_ID) })
                }
            }.onFailure {
                add(app.getString(R.string.label_default) to 0)
            }
        }
    }

    var defaultTagName: String
        get() = sp.getString("default_tag_name", null)?.takeIf { it.isNotBlank() } ?: "默认"
        set(value) = sp.edit { putString("default_tag_name", value.trim().ifEmpty { "默认" }) }

    val builtInTagNames: Map<Int, String>
        get() = mapOf(TAG_DEFAULT to defaultTagName)

    fun nextCustomTagId(): Int {
        val used = tags.map { it.second }.toSet() + getHiddenTagEntries().map { it.second }.toSet()
        var c = (System.currentTimeMillis() and 0x7FFFFFFFL).toInt().coerceAtLeast(100)
        while (c in used || c <= 0) c++
        return c
    }

    fun ensureBuiltInTags() {
        if (sp.getString("default_tag_name", null) == "冷宫") {
            sp.edit { remove("default_tag_name") }
        }
        var changed = tags.removeAll { it.second in listOf(TAG_USER, TAG_SYSTEM, -3, -4) }
        for (i in tags.indices) {
            val target = builtInTagNames[tags[i].second]
            if (target != null && tags[i].first != target) {
                tags[i] = target to tags[i].second
                changed = true
            }
        }
        val rawHidden = sp.getStringSet("hidden_tags", emptySet()) ?: emptySet()
        val hidden = rawHidden.filterTo(mutableSetOf()) { entry ->
            entry.toIntOrNull() in builtInTagNames || entry.startsWith("custom:")
        }
        if (hidden.size != rawHidden.size) sp.edit { putStringSet("hidden_tags", hidden) }
        builtInTagNames.forEach { (id, name) ->
            if (id.toString() !in hidden && tags.none { it.second == id }) {
                tags.add(0, name to id)
                changed = true
            }
        }
        if (tags.isEmpty()) { tags.add(defaultTagName to TAG_DEFAULT); changed = true }
        if (changed) saveTags()
    }

    fun hideTag(tag: Pair<String, Int>) {
        val hidden = (sp.getStringSet("hidden_tags", emptySet()) ?: emptySet()).toMutableSet()
        if (tag.second == TAG_DEFAULT) hidden.add(TAG_DEFAULT.toString())
        else hidden.add("custom:${tag.second}:${tag.first}")
        sp.edit { putStringSet("hidden_tags", hidden) }
        tags.removeAll { it.second == tag.second }
        saveTags()
    }

    fun getHiddenTagEntries(): List<Triple<String, Int, String>> {
        val raw = sp.getStringSet("hidden_tags", emptySet()) ?: emptySet()
        return raw.mapNotNull { entry ->
            when {
                entry == TAG_DEFAULT.toString() -> Triple(entry, TAG_DEFAULT, defaultTagName)
                entry.startsWith("custom:") -> {
                    val parts = entry.split(":", limit = 3)
                    val id = parts.getOrNull(1)?.toIntOrNull()
                    val name = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
                    if (id != null && name != null) Triple(entry, id, name) else null
                }
                else -> null
            }
        }
    }

    fun restoreHiddenTags(rawKeys: Set<String>) {
        val hidden = (sp.getStringSet("hidden_tags", emptySet()) ?: emptySet()).toMutableSet()
        getHiddenTagEntries().filter { it.first in rawKeys }.forEach { (key, id, name) ->
            hidden.remove(key)
            if (tags.none { it.second == id }) {
                if (id == TAG_DEFAULT) tags.add(0, defaultTagName to id) else tags.add(name to id)
            }
        }
        sp.edit { putStringSet("hidden_tags", hidden) }
        saveTags()
    }

    fun saveTags() {
        if (!HFiles.exists(dir)) HFiles.createDirectories(dir)
        HFiles.write(tagsPath, JSONArray().run {
            tags.forEach {
                put(JSONObject().put(KEY_TAG, it.first).put(KEY_ID, it.second))
            }
            toString()
        })
        writeAutoSnapshot()
    }

    fun changeAppsSort(sort: String) = sp.edit { putString(SORT_BY, sort) }

    fun changeAppsFilter(filter: String, enabled: Boolean) = sp.edit { putBoolean(filter, enabled) }

    fun getTempUnfrozenPkgs(): Set<String> =
        sp.getStringSet("temp_unfrozen_pkgs", emptySet()) ?: emptySet()

    fun addTempUnfrozenPkg(pkg: String, durationMinutes: Long = 0L) {
        val next = getTempUnfrozenPkgs().toMutableSet().apply { add(pkg) }
        sp.edit {
            putStringSet("temp_unfrozen_pkgs", next)
            if (durationMinutes > 0L) putLong("temp_deadline_$pkg", System.currentTimeMillis() + durationMinutes * 60_000L)
            else remove("temp_deadline_$pkg")
        }
    }

    fun getTempUnfrozenRemainingMin(pkg: String): Int {
        val dl = sp.getLong("temp_deadline_$pkg", 0L)
        if (dl <= 0L) return 0
        val rem = dl - System.currentTimeMillis()
        return if (rem > 0L) ((rem + 59_999L) / 60_000L).toInt() else 0
    }

    fun removeTempUnfrozenPkg(pkg: String) {
        val cur = getTempUnfrozenPkgs()
        sp.edit {
            if (pkg in cur) putStringSet("temp_unfrozen_pkgs", cur - pkg)
            remove("temp_deadline_$pkg")
        }
    }

    fun getFocusSnapshotPkgs(): Set<String> =
        sp.getStringSet("focus_snapshot_pkgs", emptySet()) ?: emptySet()

    fun setFocusSnapshotPkgs(pkgs: Set<String>) {
        sp.edit {
            if (pkgs.isEmpty()) remove("focus_snapshot_pkgs")
            else putStringSet("focus_snapshot_pkgs", pkgs)
        }
    }

    var defaultTempUnfreezeOnLaunch: Boolean
        get() = sp.getBoolean("default_temp_unfreeze_launch", false)
        set(value) = sp.edit { putBoolean("default_temp_unfreeze_launch", value) }

    var gestureHintShown: Boolean
        get() = sp.getBoolean("gesture_hint_shown", false)
        set(value) = sp.edit { putBoolean("gesture_hint_shown", value) }

    var scheduledFreezeEnabled: Boolean
        get() = sp.getBoolean("scheduled_freeze_enabled", false)
        set(value) = sp.edit { putBoolean("scheduled_freeze_enabled", value) }

    var scheduledFreezeMinutes: Int
        get() = sp.getInt("scheduled_freeze_minutes", 60)
        set(value) = sp.edit { putInt("scheduled_freeze_minutes", value) }

    fun writeAutoSnapshot() {
        runCatching {
            val extDir = app.getExternalFilesDir(null) ?: return
            if (!extDir.exists()) extDir.mkdirs()
            java.io.File(extDir, "Hail_AutoBackup_Latest.json").writeText(exportBackupJson(), Charsets.UTF_8)
        }
    }

    fun restoreAutoSnapshot(): Boolean {
        val file = java.io.File(app.getExternalFilesDir(null), "Hail_AutoBackup_Latest.json")
        if (!file.exists()) return false
        return importBackupJson(file.readText(Charsets.UTF_8))
    }

    fun hasAutoSnapshot(): Boolean =
        java.io.File(app.getExternalFilesDir(null), "Hail_AutoBackup_Latest.json").exists()

    fun exportBackupJson(): String {
        fun dumpPrefs(prefs: android.content.SharedPreferences): JSONObject = JSONObject().apply {
            prefs.all.forEach { (k, v) ->
                val item = JSONObject()
                when (v) {
                    is Boolean -> item.put("t", "B").put("v", v)
                    is Int -> item.put("t", "I").put("v", v)
                    is Long -> item.put("t", "L").put("v", v)
                    is Float -> item.put("t", "F").put("v", v.toDouble())
                    is String -> item.put("t", "S").put("v", v)
                    is Set<*> -> item.put("t", "SS").put("v", JSONArray(v.filterIsInstance<String>()))
                }
                if (item.has("t")) put(k, item)
            }
        }
        return JSONObject().apply {
            put("version", 1)
            put("apps", runCatching { JSONArray(HFiles.read(appsPath)) }.getOrElse { JSONArray() })
            put("tags", runCatching { JSONArray(HFiles.read(tagsPath)) }.getOrElse { JSONArray() })
            put("prefs", dumpPrefs(sp))
            put("theme_prefs", dumpPrefs(app.getSharedPreferences("hail_theme_prefs", android.content.Context.MODE_PRIVATE)))
        }.toString(2)
    }

    fun importBackupJson(raw: String): Boolean = runCatching {
        val root = JSONObject(raw)
        if (!root.has("apps") && !root.has("prefs")) return false
        fun restorePrefs(prefs: android.content.SharedPreferences, obj: JSONObject?) {
            obj ?: return
            prefs.edit {
                clear()
                obj.keys().forEach { k ->
                    val item = obj.optJSONObject(k) ?: return@forEach
                    when (item.optString("t")) {
                        "B" -> putBoolean(k, item.optBoolean("v"))
                        "I" -> putInt(k, item.optInt("v"))
                        "L" -> putLong(k, item.optLong("v"))
                        "F" -> putFloat(k, item.optDouble("v").toFloat())
                        "S" -> putString(k, item.optString("v"))
                        "SS" -> item.optJSONArray("v")?.let { arr ->
                            putStringSet(k, (0 until arr.length()).map { arr.getString(it) }.toSet())
                        }
                    }
                }
            }
        }
        if (!HFiles.exists(dir)) HFiles.createDirectories(dir)
        root.optJSONArray("apps")?.let { arr ->
            HFiles.write(appsPath, arr.toString())
            checkedList.clear()
            for (i in 0 until arr.length()) {
                with(arr.getJSONObject(i)) {
                    checkedList.add(AppInfo(
                        packageName = getString(KEY_PACKAGE),
                        pinned = optBoolean(KEY_PINNED),
                        whitelisted = optBoolean(KEY_WHITELISTED),
                        tagIdList = optJSONArray(KEY_TAGS)?.let { MutableList(it.length()) { idx -> it.getInt(idx) } } ?: mutableListOf(optInt(KEY_TAG))
                    ))
                }
            }
        }
        root.optJSONArray("tags")?.let { arr ->
            HFiles.write(tagsPath, arr.toString())
            tags.clear()
            for (i in 0 until arr.length()) {
                with(arr.getJSONObject(i)) { tags.add(getString(KEY_TAG) to getInt(KEY_ID)) }
            }
            ensureBuiltInTags()
        }
        restorePrefs(sp, root.optJSONObject("prefs"))
        val themePrefs = app.getSharedPreferences("hail_theme_prefs", android.content.Context.MODE_PRIVATE)
        restorePrefs(themePrefs, root.optJSONObject("theme_prefs"))
        if (themePrefs.getInt("bg_mode", 0) == 3 && !ThemeCustomizer.wallpaperFile(app).exists()) {
            themePrefs.edit { putInt("bg_mode", 0) }
        }
        true
    }.getOrDefault(false)

    fun pruneUninstalledApps(): Int {
        val before = checkedList.size
        checkedList.removeAll { it.applicationInfo == null }
        val removed = before - checkedList.size
        if (removed > 0) saveApps()
        return removed
    }

    fun clearTempUnfrozenPkgs() {
        if (getTempUnfrozenPkgs().isNotEmpty()) sp.edit { remove("temp_unfrozen_pkgs") }
    }
}
