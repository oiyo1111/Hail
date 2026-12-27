package com.aistra.hail.app

import android.content.pm.ApplicationInfo
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.ui.apps.AppsAdapter
import com.aistra.hail.utils.HPackages
import com.aistra.hail.utils.NameComparator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object AppRepository {
    data class AppEntry(
        val info: ApplicationInfo,
        val label: String,
        val labelLow: String,
        val pkgLow: String,
        val isSystem: Boolean,
        val frozen: Boolean,
        val uninstalled: Boolean
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadMutex = Mutex()

    @Volatile
    var cachedEntries: List<AppEntry> = emptyList()
        private set

    @Volatile
    var metaMap: Map<String, AppsAdapter.AppMeta> = emptyMap()
        private set

    fun warmUpAsync() {
        scope.launch {
            refreshNow()
        }
    }

    suspend fun getOrLoad(): List<AppEntry> {
        val snap = cachedEntries
        if (snap.isNotEmpty()) return snap
        return refreshNow()
    }

    suspend fun refreshNow(): List<AppEntry> = loadMutex.withLock {
        withContext(Dispatchers.IO) {
            val pm = app.packageManager
            val selfPkg = app.packageName
            val list = HPackages.getInstalledApplications().asSequence()
                .filter { it.packageName != selfPkg }
                .map { info ->
                    val lbl = info.loadLabel(pm).toString()
                    val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isUninst = (info.flags and ApplicationInfo.FLAG_INSTALLED) != ApplicationInfo.FLAG_INSTALLED
                    val isFrz = AppManager.isAppFrozen(info.packageName)
                    AppEntry(
                        info = info,
                        label = lbl,
                        labelLow = lbl.lowercase(),
                        pkgLow = info.packageName.lowercase(),
                        isSystem = isSys,
                        frozen = isFrz,
                        uninstalled = isUninst
                    )
                }
                .sortedWith { a, b -> NameComparator.compare(a.label, b.label) }
                .toList()

            val metas = HashMap<String, AppsAdapter.AppMeta>(list.size)
            for (e in list) {
                metas[e.info.packageName] = AppsAdapter.AppMeta(e.label, e.frozen, e.uninstalled)
            }
            cachedEntries = list
            metaMap = metas
            list
        }
    }

    fun updateFrozenState(packageName: String, frozen: Boolean) {
        val current = cachedEntries
        if (current.isEmpty()) return
        val idx = current.indexOfFirst { it.info.packageName == packageName }
        if (idx < 0) return
        val old = current[idx]
        if (old.frozen == frozen) return
        val updated = old.copy(frozen = frozen)
        val nextList = current.toMutableList().apply { set(idx, updated) }
        val nextMeta = HashMap(metaMap).apply {
            put(packageName, AppsAdapter.AppMeta(updated.label, frozen, updated.uninstalled))
        }
        cachedEntries = nextList
        metaMap = nextMeta
    }
}
