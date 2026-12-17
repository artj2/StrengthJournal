package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.domain.ActivityTypeVisuals
import com.strengthjournal.app.domain.model.ActivityTypeFilterOption
import com.strengthjournal.app.domain.model.ApiKeyExpiryState
import com.strengthjournal.app.domain.model.DistanceUnit
import com.strengthjournal.app.domain.model.TrainingLogActivity
import com.strengthjournal.app.domain.model.TrainingLogDay
import com.strengthjournal.app.domain.model.TrainingLogWeek
import com.strengthjournal.app.ui.util.ErrorMessageMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class TrainingLogUiState(
    val isLoading: Boolean = true,
    val weeks: List<TrainingLogWeek> = emptyList(),
    val totalActivityCount: Int = 0,
    val filteredActivityCount: Int = 0,
    val availableActivityTypes: List<ActivityTypeFilterOption> = emptyList(),
    val selectedActivityTypes: Set<String> = emptySet(),
    val isFilterOpen: Boolean = false,
    val isSyncing: Boolean = false,
    val hasApiKey: Boolean = false,
    val apiKeyExpiryState: ApiKeyExpiryState = ApiKeyExpiryState.NotConfigured,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val includeRunningInWeeklyDistance: Boolean = true,
    val includeHikingInWeeklyDistance: Boolean = false,
    val includeWalkingInWeeklyDistance: Boolean = false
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

        val distanceTypes = buildSet {
            if (prefs.includeRunningInWeeklyDistance) add(ActivityTypeVisuals.TYPE_RUNNING)
            if (prefs.includeHikingInWeeklyDistance) add(ActivityTypeVisuals.TYPE_HIKING)
            if (prefs.includeWalkingInWeeklyDistance) add(ActivityTypeVisuals.TYPE_WALKING)
        }

        val weeks = buildWeeks(filtered, distanceTypes)

        TrainingLogUiState(
            isLoading = false,
            weeks = weeks,
            totalActivityCount = allActivities.size,
            filteredActivityCount = filtered.size,
            availableActivityTypes = availableTypes,
            selectedActivityTypes = effectiveSelected,
            isFilterOpen = filterOpen,
            isSyncing = syncing,
            hasApiKey = prefs.hasApiKey,
            apiKeyExpiryState = prefs.expiryState,
            distanceUnit = prefs.distanceUnit,
            includeRunningInWeeklyDistance = prefs.includeRunningInWeeklyDistance,
            includeHikingInWeeklyDistance = prefs.includeHikingInWeeklyDistance,
            includeWalkingInWeeklyDistance = prefs.includeWalkingInWeeklyDistance
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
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

    fun setIncludeRunningInWeeklyDistance(include: Boolean) {
        viewModelScope.launch {
            repository.setIncludeRunningInWeeklyDistance(include)
        }
    }

    fun setIncludeHikingInWeeklyDistance(include: Boolean) {
        viewModelScope.launch {
            repository.setIncludeHikingInWeeklyDistance(include)
        }
    }

    fun setIncludeWalkingInWeeklyDistance(include: Boolean) {
        viewModelScope.launch {
            repository.setIncludeWalkingInWeeklyDistance(include)
        }
    }

    fun synchronise() {
        if (repository.isSyncing.value) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val message = ErrorMessageMapper.formatSyncResult(app, repository.synchroniseNewWorkouts())
            _snackbarMessages.trySend(message)
        }
    }

    private fun buildWeeks(
        activities: List<TrainingLogActivity>,
        weeklyDistanceTypes: Set<String>
    ): List<TrainingLogWeek> {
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
            val totalDistanceMeters = if (weeklyDistanceTypes.isEmpty()) {
                0.0
            } else {
                days.sumOf { d ->
                    d.activities
                        .filter { it.canonicalTypeKey in weeklyDistanceTypes }
                        .sumOf { it.distanceMeters?.takeIf { meters -> meters > 0.0 } ?: 0.0 }
                }
            }
            weeks.add(
                TrainingLogWeek(
                    weekStartMonday = weekMonday,
                    weekEndSunday = weekMonday.plusDays(6),
                    totalDurationSeconds = totalSeconds,
                    totalDistanceMeters = totalDistanceMeters,
                    days = days
                )
            )
            weekMonday = weekMonday.minusWeeks(1)
            safetyCount++
        }

        return weeks
    }
}
