package com.aistra.hail.app

import android.content.Context
import androidx.core.content.edit
import com.aistra.hail.HailApp.Companion.app
import org.json.JSONArray
import org.json.JSONObject

object SceneManager {
    private const val PREF_NAME = "hail_scenes_prefs"
    private const val KEY_SCENES = "scenes_json"
    private const val KEY_ACTIVE = "active_scene"
    const val TILE_ACTION_SCENE = "scene_cycle"

    private fun prefs(context: Context = app) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getScenes(context: Context = app): List<Pair<String, Set<String>>> {
        val raw = prefs(context).getString(KEY_SCENES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.getJSONObject(i)
                val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val pkgsArr = obj.optJSONArray("pkgs") ?: JSONArray()
                val pkgs = (0 until pkgsArr.length()).mapNotNull { j -> pkgsArr.optString(j).takeIf { it.isNotBlank() } }.toSet()
                name to pkgs
            }
        }.getOrDefault(emptyList())
    }

    fun getActiveScene(context: Context = app): String =
        prefs(context).getString(KEY_ACTIVE, "") ?: ""

    fun saveCurrentAsScene(name: String, context: Context = app) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val runningPkgs = HailData.checkedList
            .filter { it.applicationInfo != null && !AppManager.isAppFrozen(it.packageName) }
            .map { it.packageName }
            .toSet()
        val list = getScenes(context).filterNot { it.first == cleanName }.toMutableList()
        list.add(cleanName to runningPkgs)
        saveAll(list, cleanName, context)
    }

    fun deleteScene(name: String, context: Context = app) {
        val list = getScenes(context).filterNot { it.first == name }
        val nextActive = if (getActiveScene(context) == name) "" else getActiveScene(context)
        saveAll(list, nextActive, context)
    }

    fun applyScene(name: String, context: Context = app): Boolean {
        val target = getScenes(context).firstOrNull { it.first == name } ?: return false
        val targetPkgs = target.second
        val toUnfreeze = HailData.checkedList.filter { it.packageName in targetPkgs && AppManager.isAppFrozen(it.packageName) }
        val toFreeze = HailData.checkedList.filter { it.packageName !in targetPkgs && it.applicationInfo != null && !AppManager.isAppFrozen(it.packageName) }
        if (toUnfreeze.isNotEmpty()) AppManager.setListFrozen(false, *toUnfreeze.toTypedArray())
        if (toFreeze.isNotEmpty()) AppManager.setListFrozen(true, *toFreeze.toTypedArray())
        HailData.clearTempUnfrozenPkgs()
        prefs(context).edit { putString(KEY_ACTIVE, name) }
        app.setAutoFreezeService(context = context)
        return true
    }

    fun cycleNextScene(context: Context = app): String? {
        val scenes = getScenes(context)
        if (scenes.isEmpty()) return null
        val cur = getActiveScene(context)
        val idx = scenes.indexOfFirst { it.first == cur }
        val next = scenes[(idx + 1) % scenes.size].first
        applyScene(next, context)
        return next
    }

    fun exportJson(context: Context = app): String = prefs(context).getString(KEY_SCENES, "[]") ?: "[]"

    fun importJson(raw: String, context: Context = app) {
        if (raw.isNotBlank()) prefs(context).edit { putString(KEY_SCENES, raw) }
    }

    private fun saveAll(list: List<Pair<String, Set<String>>>, active: String, context: Context) {
        val arr = JSONArray()
        list.forEach { (n, pkgs) ->
            val pArr = JSONArray().apply { pkgs.forEach { put(it) } }
            arr.put(JSONObject().put("name", n).put("pkgs", pArr))
        }
        prefs(context).edit {
            putString(KEY_SCENES, arr.toString())
            putString(KEY_ACTIVE, active)
        }
    }
}
