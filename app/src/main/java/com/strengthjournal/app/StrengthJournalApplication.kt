package com.strengthjournal.app

import android.app.Application
import com.strengthjournal.app.data.backup.BackupSettingsStore
import com.strengthjournal.app.data.local.PreferencesRepository
import com.strengthjournal.app.data.local.StrengthJournalDatabase
import com.strengthjournal.app.data.remote.GarminPersonalApiClient
import com.strengthjournal.app.data.repository.StrengthJournalRepository
import com.strengthjournal.app.data.repository.TrainingPlanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class StrengthJournalApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var database: StrengthJournalDatabase
        private set

    lateinit var backupSettingsStore: BackupSettingsStore
        private set

    lateinit var repository: StrengthJournalRepository
        private set

    lateinit var trainingPlanRepository: TrainingPlanRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = StrengthJournalDatabase.getInstance(this)
        backupSettingsStore = BackupSettingsStore(this)
        val preferencesRepository = PreferencesRepository(
            context = this,
            appScope = applicationScope
        )
        val apiClient = GarminPersonalApiClient()
        repository = StrengthJournalRepository(
            context = this,
            dao = database.strengthJournalDao(),
            preferencesRepository = preferencesRepository,
            apiClient = apiClient
        )
        trainingPlanRepository = TrainingPlanRepository(
            dao = database.trainingPlanDao()
        )
    }
}
