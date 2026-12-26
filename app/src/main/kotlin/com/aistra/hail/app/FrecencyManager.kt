package com.aistra.hail.app

import android.content.Context
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object FrecencyManager {
    private const val FILE_NAME = "frecency_stats.json"
    private const val MAX_TIMESTAMPS = 20
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    private val launchRecords = ConcurrentHashMap<String, MutableList<Long>>()
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var saveJob: Job? = null
    private lateinit var statsFile: File

    fun init(context: Context) {
        statsFile = File(context.filesDir, FILE_NAME)
        loadFromDisk()
    }

    fun recordLaunch(packageName: String) {
        val now = System.currentTimeMillis()
        val list = launchRecords.getOrPut(packageName) { mutableListOf() }
        synchronized(list) {
            list.add(0, now)
            if (list.size > MAX_TIMESTAMPS) {
                list.subList(MAX_TIMESTAMPS, list.size).clear()
            }
        }
        scheduleSave()
    }

    fun getScore(packageName: String): Double {
        val list = launchRecords[packageName] ?: return 0.0
        val now = System.currentTimeMillis()
        var score = 0.0
        synchronized(list) {
            for (ts in list) {
                val age = now - ts
                score += when {
                    age <= DAY_MS -> 10.0
                    age <= 7 * DAY_MS -> 5.0
                    age <= 30 * DAY_MS -> 2.0
                    else -> 0.5
                }
            }
        }
        return score
    }

    fun getDaysSinceLastLaunch(packageName: String): Int {
        val last = launchRecords[packageName]?.firstOrNull() ?: return 999
        return ((System.currentTimeMillis() - last) / DAY_MS).toInt()
    }

    fun isFrequent(packageName: String, isPinned: Boolean = false, threshold: Double = 5.0): Boolean {
        return isPinned || getScore(packageName) >= threshold
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = ioScope.launch {
            delay(1000L)
            if (::statsFile.isInitialized) {
                val obj = JSONObject()
                launchRecords.forEach { (pkg, times) ->
                    synchronized(times) { obj.put(pkg, JSONArray(times)) }
                }
                statsFile.writeText(obj.toString())
            }
        }
    }

    private fun loadFromDisk() {
        if (::statsFile.isInitialized && statsFile.exists()) {
            runCatching {
                val obj = JSONObject(statsFile.readText())
                obj.keys().forEach { pkg ->
                    val arr = obj.getJSONArray(pkg)
                    val list = mutableListOf<Long>()
                    val cutoff = System.currentTimeMillis() - 60 * DAY_MS
                    for (i in 0 until arr.length()) { val ts = arr.getLong(i); if (ts >= cutoff) list.add(ts) }
                    if (list.isNotEmpty()) launchRecords[pkg] = list
                }
            }
        }
    }
}
