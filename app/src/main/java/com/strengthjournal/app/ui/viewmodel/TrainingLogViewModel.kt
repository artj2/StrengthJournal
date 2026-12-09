package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.R
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.data.repository.SyncResult
import com.strengthjournal.app.domain.ActivityTypeVisuals
import com.strengthjournal.app.domain.model.ActivityTypeFilterOption
import com.strengthjournal.app.domain.model.ApiKeyExpiryState
import com.strengthjournal.app.domain.model.DistanceUnit
import com.strengthjournal.app.domain.model.TrainingLogActivity
import com.strengthjournal.app.domain.model.TrainingLogDay
import com.strengthjournal.app.domain.model.TrainingLogWeek
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class TrainingLogUiState(
    val weeks: List<TrainingLogWeek> = emptyList(),
    val totalActivityCount: Int = 0,
    val filteredActivityCount: Int = 0,
    val availableActivityTypes: List<ActivityTypeFilterOption> = emptyList(),
    val selectedActivityTypes: Set<String> = emptySet(),
    val isFilterOpen: Boolean = false,
    val isSyncing: Boolean = false,
    val hasApiKey: Boolean = false,
    val apiKeyExpiryState: ApiKeyExpiryState = ApiKeyExpiryState.NotConfigured,
    val distanceUnit: DistanceUnit = DistanceUnit.KM
)

class TrainingLogViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as StrengthJournalApplication).repository

    private val selectedActivityTypes = MutableStateFlow<Set<String>>(emptySet())
    private val isFilterOpen = MutableStateFlow(false)

    private val _snackbarMessages = Channel<String>(Channel.BUFFERED)
    val snackbarMessages: Flow<String> = _snackbarMessages.receiveAsFlow()

    val uiState: StateFlow<TrainingLogUiState> = combine(
        repository.observeTrainingLogActivities(),
        repository.userPreferences,
        repository.isSyncing,
        selectedActivityTypes,
        isFilterOpen
    ) { allActivities, prefs, syncing, selectedTypes, filterOpen ->
        val groupedByType = allActivities.groupBy { it.canonicalTypeKey }
        val availableTypes = groupedByType.entries
            .map { (canonical, list) ->
                ActivityTypeFilterOption(
                    canonicalTypeKey = canonical,
                    sampleRawTypeKey = list.first().rawTypeKey,
                    count = list.size
                )
            }
            .sortedWith(
                compareByDescending<ActivityTypeFilterOption> {
                    it.canonicalTypeKey == ActivityTypeVisuals.TYPE_STRENGTH
                }.thenByDescending { it.count }
            )

        val validTypeKeys = groupedByType.keys
        val effectiveSelected = selectedTypes.filterTo(LinkedHashSet()) { it in validTypeKeys }

        val filtered = if (effectiveSelected.isEmpty()) {
            allActivities
        } else {
            allActivities.filter { it.canonicalTypeKey in effectiveSelected }
        }

        val weeks = buildWeeks(filtered)

        TrainingLogUiState(
            weeks = weeks,
            totalActivityCount = allActivities.size,
            filteredActivityCount = filtered.size,
            availableActivityTypes = availableTypes,
            selectedActivityTypes = effectiveSelected,
            isFilterOpen = filterOpen,
            isSyncing = syncing,
            hasApiKey = prefs.hasApiKey,
            apiKeyExpiryState = prefs.expiryState,
            distanceUnit = prefs.distanceUnit
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrainingLogUiState()
    )

    fun toggleFilterOpen() {
        isFilterOpen.value = !isFilterOpen.value
    }

    fun closeFilter() {
        isFilterOpen.value = false
    }

    fun toggleActivityType(canonicalTypeKey: String) {
        val current = selectedActivityTypes.value
        selectedActivityTypes.value = if (canonicalTypeKey in current) {
            current - canonicalTypeKey
        } else {
            current + canonicalTypeKey
        }
    }

    fun clearActivityTypeFilter() {
        selectedActivityTypes.value = emptySet()
    }

    fun synchronise() {
        if (repository.isSyncing.value) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val message = when (val result = repository.synchroniseNewWorkouts()) {
                is SyncResult.Success -> when {
                    result.addedCount > 0 -> app.resources.getQuantityString(
                        R.plurals.sync_result_added,
                        result.addedCount,
                        result.addedCount
                    )
                    result.totalInRange == 0 -> app.getString(R.string.sync_result_none_in_range)
                    else -> app.getString(R.string.sync_result_up_to_date)
                }
                SyncResult.AlreadyInProgress -> app.getString(R.string.sync_error_already_in_progress)
                SyncResult.NoApiKey -> app.getString(R.string.sync_error_no_api_key)
                SyncResult.KeyExpiredOrInvalid -> app.getString(R.string.sync_error_key_expired)
                SyncResult.AccessDenied -> app.getString(R.string.sync_error_access_denied)
                is SyncResult.NetworkError -> app.getString(R.string.sync_error_network, result.detail)
                is SyncResult.Failure -> app.getString(R.string.sync_error_generic, result.detail)
            }
            _snackbarMessages.trySend(message)
        }
    }

    private fun buildWeeks(activities: List<TrainingLogActivity>): List<TrainingLogWeek> {
        if (activities.isEmpty()) return emptyList()

        val today = LocalDate.now(ZoneId.systemDefault())
        val currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val earliestDate = activities.minOf { it.localDate }
        val earliestMonday = earliestDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val byDate = activities.groupBy { it.localDate }

        val weeks = ArrayList<TrainingLogWeek>()
        var weekMonday = currentMonday
        var safetyCount = 0
        val maxWeeks = 1040 // ~20 years

        while (!weekMonday.isBefore(earliestMonday) && safetyCount < maxWeeks) {
            val days = (0L..6L).map { offset ->
                val date = weekMonday.plusDays(offset)
                val dayActivities = byDate[date]
                    .orEmpty()
                    .sortedByDescending { it.durationSeconds }
                TrainingLogDay(
                    date = date,
                    isToday = date == today,
                    activities = dayActivities
                )
            }
            val totalSeconds = days.sumOf { d -> d.activities.sumOf { it.durationSeconds } }
            weeks.add(
                TrainingLogWeek(
                    weekStartMonday = weekMonday,
                    weekEndSunday = weekMonday.plusDays(6),
                    totalDurationSeconds = totalSeconds,
                    days = days
                )
            )
            weekMonday = weekMonday.minusWeeks(1)
            safetyCount++
        }

        return weeks
    }
}
