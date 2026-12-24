package com.aistra.hail.app

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.edit
import com.aistra.hail.utils.HPackages
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object BackupManager {
    private const val FILE_NAME = "Hail_Backup.json"

    fun buildBackupJson(context: Context): String {
        val root = JSONObject().put("version", 1).put("exportedAt", System.currentTimeMillis())
        val tagsArr = JSONArray()
        HailData.tags.forEach { (name, id) -> tagsArr.put(JSONObject().put("name", name).put("id", id)) }
        root.put("tags", tagsArr)
        val appsArr = JSONArray()
        HailData.checkedList.forEach { info ->
            val tIds = JSONArray().apply { info.tagIdList.forEach { put(it) } }
            appsArr.put(JSONObject().put("pkg", info.packageName).put("pinned", info.pinned).put("whitelisted", info.whitelisted).put("tags", tIds))
        }
        root.put("apps", appsArr)
        val tp = context.getSharedPreferences("hail_theme_prefs", Context.MODE_PRIVATE)
        root.put("theme", JSONObject()
            .put("use_dynamic_color", tp.getBoolean("use_dynamic_color", true))
            .put("bg_mode", tp.getString("bg_mode", "system"))
            .put("custom_bg_color", tp.getInt("custom_bg_color", 0))
        )
        root.put("scenes", JSONArray(SceneManager.exportJson(context)))
        return root.toString(2)
    }

    fun exportToDownloads(context: Context): Result<String> = runCatching {
        val json = buildBackupJson(context).toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            resolver.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(FILE_NAME))
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("无法创建下载文件")
            resolver.openOutputStream(uri)?.use { it.write(json) } ?: error("无法写入输出流")
            "Download/$FILE_NAME"
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, FILE_NAME)
            file.writeBytes(json)
            file.absolutePath
        }
    }

    fun restoreFromDownloads(context: Context): Result<Int> = runCatching {
        val raw = readBackupText(context) ?: error("未找到 Download/$FILE_NAME")
        val root = JSONObject(raw)
        val tagsArr = root.optJSONArray("tags") ?: JSONArray()
        val restoredTags = mutableListOf<Pair<String, Int>>()
        for (i in 0 until tagsArr.length()) {
            val obj = tagsArr.getJSONObject(i)
            val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
            val id = obj.optInt("id", HailData.TAG_DEFAULT)
            if (restoredTags.none { it.second == id }) restoredTags.add(name to id)
        }
        if (restoredTags.isNotEmpty()) {
            HailData.tags.clear()
            HailData.tags.addAll(restoredTags)
            HailData.ensureBuiltInTags()
            HailData.saveTags()
        }
        val validTagIds = HailData.tags.map { it.second }.toSet()
        val appsArr = root.optJSONArray("apps") ?: JSONArray()
        val restoredApps = mutableListOf<AppInfo>()
        for (i in 0 until appsArr.length()) {
            val obj = appsArr.getJSONObject(i)
            val pkg = obj.optString("pkg").takeIf { it.isNotBlank() } ?: continue
            if (HPackages.getApplicationInfoOrNull(pkg) == null) continue
            val tArr = obj.optJSONArray("tags") ?: JSONArray()
            val tagIds = mutableListOf<Int>()
            for (j in 0 until tArr.length()) {
                val tid = tArr.optInt(j, HailData.TAG_DEFAULT)
                if (tid in validTagIds && tid !in tagIds) tagIds.add(tid)
            }
            if (tagIds.isEmpty()) tagIds.add(HailData.TAG_DEFAULT)
            restoredApps.add(AppInfo(pkg, obj.optBoolean("pinned", false), obj.optBoolean("whitelisted", false), tagIds))
        }
        HailData.checkedList.clear()
        HailData.checkedList.addAll(restoredApps)
        HailData.saveApps()
        root.optJSONObject("theme")?.let { th ->
            context.getSharedPreferences("hail_theme_prefs", Context.MODE_PRIVATE).edit {
                putBoolean("use_dynamic_color", th.optBoolean("use_dynamic_color", true))
                putString("bg_mode", th.optString("bg_mode", "system"))
                putInt("custom_bg_color", th.optInt("custom_bg_color", 0))
            }
        }
        root.optJSONArray("scenes")?.let { SceneManager.importJson(it.toString(), context) }
        restoredApps.size
    }

    private fun readBackupText(context: Context): String? {
        val direct = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FILE_NAME)
        if (direct.exists() && direct.canRead()) return direct.readText(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            resolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(FILE_NAME), null)?.use { c ->
                if (c.moveToFirst()) {
                    val uri = android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0))
                    return resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }
            }
        }
        return null
    }
}
