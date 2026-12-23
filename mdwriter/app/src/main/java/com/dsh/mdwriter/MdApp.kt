package com.dsh.mdwriter

import android.app.Application
import com.dsh.mdwriter.data.AiRepository
import com.dsh.mdwriter.data.AppDatabase
import com.dsh.mdwriter.data.DocumentRepository
import com.dsh.mdwriter.data.FileStore
import com.dsh.mdwriter.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MdApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.get(this) }

    val fileStore: FileStore by lazy { FileStore(this) }

    val repository: DocumentRepository by lazy {
        DocumentRepository(database, fileStore)
    }

    val aiRepository: AiRepository by lazy { AiRepository(settings) }

    val settings: SettingsRepository by lazy { SettingsRepository(this) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        scope.launch { runCatching { repository.ensureSeeded() } }
        scope.launch {
            val prefs = getSharedPreferences("mdwriter_settings", MODE_PRIVATE)
            if (!prefs.getBoolean("null_cleanup_done", false)) {
                runCatching { repository.cleanupNullArtifacts() }
                prefs.edit().putBoolean("null_cleanup_done", true).apply()
            }
        }
    }
}
