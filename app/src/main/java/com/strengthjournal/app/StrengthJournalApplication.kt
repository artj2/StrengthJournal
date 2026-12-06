package com.strengthjournal.app

import android.app.Application
import com.strengthjournal.app.data.local.PreferencesRepository
import com.strengthjournal.app.data.local.StrengthJournalDatabase
import com.strengthjournal.app.data.remote.GarminPersonalApiClient
import com.strengthjournal.app.data.repository.StrengthJournalRepository

class StrengthJournalApplication : Application() {
    lateinit var repository: StrengthJournalRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = StrengthJournalDatabase.getInstance(this)
        val preferencesRepository = PreferencesRepository(this)
        val apiClient = GarminPersonalApiClient()
        repository = StrengthJournalRepository(
            context = this,
            dao = database.strengthJournalDao(),
            preferencesRepository = preferencesRepository,
            apiClient = apiClient
        )
    }
}
