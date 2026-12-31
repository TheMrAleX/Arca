package com.themralex.arca

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.themralex.arca.data.BackupManager
import com.themralex.arca.data.Prefs
import com.themralex.arca.data.Repository
import com.themralex.arca.data.db.AppDatabase
import com.themralex.arca.data.meta.MetaDownloader
import com.themralex.arca.data.scan.MediaProbe
import com.themralex.arca.data.scan.Scanner
import com.themralex.arca.data.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AppDatabase.create(context)
    val prefs = Prefs(context, scope)
    val probe = MediaProbe(context)
    val backup = BackupManager(context, db, prefs)
    val scanner = Scanner(context, db, prefs, probe, backup, scope)
    val repo = Repository(context, db, prefs, scanner, probe, backup, scope)
    val meta = MetaDownloader(context, db, prefs, scope, scanner::rebuildLibrary)
    val updater = Updater(context.applicationContext, scope)
}

class ArcaApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.scope.launch { container.repo.ensureProfile() }
        container.updater.checkOnStart()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(220)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(256L * 1024 * 1024).build() }
            .build()
}

val Context.container: AppContainer get() = (applicationContext as ArcaApp).container
