package com.aero.launcher

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.database.sqlite.SQLiteException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import androidx.annotation.StringRes
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class LauncherUiState(
    val apps: List<AppInfo> = emptyList(),
    val pinnedKeys: List<String> = emptyList(),
    val backgroundAnimationEnabled: Boolean = true,
    val layoutMode: LauncherLayoutMode = LauncherLayoutMode.Auto,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val launcherApps = application.getSystemService(LauncherApps::class.java)
    private val layoutStore = HomeLayoutStore(application)
    private val preferences = LauncherPreferences(application)
    private val persistMutex = Mutex()
    private val mutableState = MutableStateFlow(
        LauncherUiState(
            backgroundAnimationEnabled = preferences.backgroundAnimationEnabled,
            layoutMode = preferences.layoutMode
        )
    )
    val state: StateFlow<LauncherUiState> = mutableState.asStateFlow()
    private var reloadJob: Job? = null
    private val packageRevisions = ConcurrentHashMap<String, AtomicLong>()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) {
            AppRepository.invalidatePackage(packageName)
            updatePackage(packageName, user)
        }

        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            AppRepository.invalidatePackage(packageName)
            removePackage(packageName, user)
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            AppRepository.invalidatePackage(packageName)
            updatePackage(packageName, user)
        }

        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) {
            packageNames.forEach {
                AppRepository.invalidatePackage(it)
                updatePackage(it, user)
            }
        }

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) {
            packageNames.forEach { removePackage(it, user) }
        }

        override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) {
            packageNames.forEach { removePackage(it, user) }
        }

        override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) {
            packageNames.forEach { updatePackage(it, user) }
        }

        override fun onShortcutsChanged(
            packageName: String,
            shortcuts: MutableList<ShortcutInfo>,
            user: UserHandle
        ) {
            updatePackage(packageName, user)
        }
    }

    init {
        AppRepository.initialize(application)
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        refreshApps()
    }

    fun refreshApps() {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true) }
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val apps = AppRepository.loadApps(getApplication())
                    val savedPins = layoutStore.readPinnedKeys()
                    val initialPins = savedPins ?: initialPinnedKeys(getApplication(), apps)
                    if (savedPins == null) layoutStore.writePinnedKeys(initialPins)
                    apps to initialPins
                }
                mutableState.update {
                    it.copy(
                        apps = loaded.first,
                        pinnedKeys = loaded.second,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            } catch (error: SecurityException) {
                mutableState.update {
                    it.copy(isLoading = false, errorMessage = message(R.string.error_package_query))
                }
            } catch (error: SQLiteException) {
                mutableState.update {
                    it.copy(isLoading = false, errorMessage = message(R.string.error_layout_save))
                }
            } catch (error: IOException) {
                mutableState.update {
                    it.copy(isLoading = false, errorMessage = message(R.string.error_layout_load))
                }
            }
        }
    }

    fun setPinned(app: AppInfo, pinned: Boolean) {
        val current = mutableState.value.pinnedKeys
        val updated = if (pinned) {
            if (app.key in current) current else current + app.key
        } else {
            current.filterNot { it == app.key }
        }
        mutableState.update { it.copy(pinnedKeys = updated, errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            persistMutex.withLock {
                try {
                    layoutStore.writePinnedKeys(mutableState.value.pinnedKeys)
                } catch (error: SQLiteException) {
                    mutableState.update {
                        it.copy(errorMessage = message(R.string.error_layout_save))
                    }
                }
            }
        }
    }

    fun setBackgroundAnimationEnabled(enabled: Boolean) {
        preferences.backgroundAnimationEnabled = enabled
        mutableState.update { it.copy(backgroundAnimationEnabled = enabled) }
    }

    fun setLayoutMode(mode: LauncherLayoutMode) {
        preferences.layoutMode = mode
        mutableState.update { it.copy(layoutMode = mode) }
    }

    fun launch(app: AppInfo) {
        try {
            AppRepository.launch(getApplication(), app)
            mutableState.update { it.copy(errorMessage = null) }
        } catch (error: ActivityNotFoundException) {
            mutableState.update {
                it.copy(errorMessage = message(R.string.error_app_unavailable))
            }
        } catch (error: SecurityException) {
            mutableState.update {
                it.copy(errorMessage = message(R.string.error_app_denied))
            }
        }
    }

    fun reportIconError() {
        mutableState.update { it.copy(errorMessage = message(R.string.error_icon)) }
    }

    fun reportSystemActionError() {
        mutableState.update {
            it.copy(errorMessage = message(R.string.error_system_panel))
        }
    }

    override fun onCleared() {
        launcherApps.unregisterCallback(callback)
        layoutStore.close()
        super.onCleared()
    }

    private fun updatePackage(packageName: String, user: UserHandle) {
        val revisionKey = packageRevisionKey(packageName, user)
        val revision = packageRevisions.computeIfAbsent(revisionKey) { AtomicLong() }.incrementAndGet()
        viewModelScope.launch {
            reloadJob?.join()
            try {
                val packageApps = withContext(Dispatchers.IO) {
                    AppRepository.loadAppsForPackage(getApplication(), packageName, user)
                }
                if (packageRevisions[revisionKey]?.get() != revision) return@launch
                mutableState.update { current ->
                    val retained = current.apps.filterNot {
                        it.packageName == packageName && it.user == user
                    }
                    current.copy(
                        apps = (retained + packageApps).sortedBy {
                            it.label.lowercase(Locale.getDefault())
                        },
                        errorMessage = null
                    )
                }
            } catch (error: SecurityException) {
                mutableState.update {
                    it.copy(errorMessage = message(R.string.error_package_update))
                }
            }
        }
    }

    private fun removePackage(packageName: String, user: UserHandle) {
        packageRevisions.computeIfAbsent(packageRevisionKey(packageName, user)) { AtomicLong() }
            .incrementAndGet()
        mutableState.update { current ->
            current.copy(
                apps = current.apps.filterNot {
                    it.packageName == packageName && it.user == user
                }
            )
        }
    }

    private fun initialPinnedKeys(context: Context, apps: List<AppInfo>): List<String> {
        val preferredPackages = AppRepository.dockPackages(context)
        val preferred = preferredPackages.mapNotNull { packageName ->
            apps.firstOrNull { it.packageName == packageName }
        }
        val ordered = preferred + apps.filter { app -> preferred.none { it.key == app.key } }
        return ordered.distinctBy { it.key }.take(16).map { it.key }
    }

    private fun message(@StringRes resourceId: Int): String =
        getApplication<Application>().getString(resourceId)

    private fun packageRevisionKey(packageName: String, user: UserHandle): String =
        "${user.hashCode()}:$packageName"
}
