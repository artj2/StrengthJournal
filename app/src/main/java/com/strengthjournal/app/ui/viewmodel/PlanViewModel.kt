package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.R
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.data.plan.PlanParseError
import com.strengthjournal.app.data.plan.TrainingPlanParser
import com.strengthjournal.app.data.repository.PlanImportCheckResult
import com.strengthjournal.app.domain.model.TrainingPlanWeek
import com.strengthjournal.app.domain.model.TrainingPlanWeekSummary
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
import java.time.LocalDate
import java.time.ZoneId

data class PendingWeekReplace(
    val existingTitle: String,
    val incomingWeek: TrainingPlanWeek,
    val normalizedJson: String
)

data class PlanUiState(
    val isLoading: Boolean = true,
    val activeWeek: TrainingPlanWeek? = null,
    val weekSummaries: List<TrainingPlanWeekSummary> = emptyList(),
    val pendingReplace: PendingWeekReplace? = null
)

class PlanViewModel(application: Application) : AndroidViewModel(application) {
    private val appInstance = application as StrengthJournalApplication
    private val repository = appInstance.trainingPlanRepository

    private val selectedWeekKey = MutableStateFlow<String?>(null)
    private val pendingReplace = MutableStateFlow<PendingWeekReplace?>(null)

    private val _snackbarMessages = Channel<String>(Channel.BUFFERED)
    val snackbarMessages: Flow<String> = _snackbarMessages.receiveAsFlow()

    val uiState: StateFlow<PlanUiState> = combine(
        repository.observeAllWeeks(),
        selectedWeekKey,
        pendingReplace
    ) { allWeeks, chosenKey, replacePrompt ->
        val summaries = allWeeks.map { w ->
            TrainingPlanWeekSummary(
                weekKey = w.weekKey,
                planName = w.planName,
                title = w.title,
                phase = w.phase,
                startDate = w.startDate,
                endDate = w.endDate,
                completedCount = w.completedWorkoutCount,
                totalWorkoutCount = w.totalWorkoutCount,
                importedAtEpochMs = w.importedAtEpochMs
            )
        }

        val active = when {
            allWeeks.isEmpty() -> null
            chosenKey != null -> allWeeks.firstOrNull { it.weekKey == chosenKey }
                ?: pickDefaultWeek(allWeeks)
            else -> pickDefaultWeek(allWeeks)
        }

        PlanUiState(
            isLoading = false,
            activeWeek = active,
            weekSummaries = summaries,
            pendingReplace = replacePrompt
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PlanUiState()
        )

    fun selectWeek(weekKey: String) {
        selectedWeekKey.value = weekKey
    }

    fun importFromClipboardText(rawText: String) {
        viewModelScope.launch {
            when (val check = repository.inspectClipboardImport(rawText)) {
                is PlanImportCheckResult.ReadyNew -> {
                    repository.saveImportedWeek(check.week, check.normalizedJson)
                    selectedWeekKey.value = check.week.weekKey
                    _snackbarMessages.trySend(
                        appInstance.getString(R.string.plan_imported_snackbar, check.week.title)
                    )
                }
                is PlanImportCheckResult.NeedsReplaceConfirmation -> {
                    pendingReplace.value = PendingWeekReplace(
                        existingTitle = check.existingTitle,
                        incomingWeek = check.week,
                        normalizedJson = check.normalizedJson
                    )
                }
                is PlanImportCheckResult.Invalid -> {
                    val msgRes = when (check.error) {
                        PlanParseError.EMPTY_INPUT -> R.string.plan_import_error_empty_clipboard
                        PlanParseError.INVALID_JSON -> R.string.plan_import_error_invalid_json
                        PlanParseError.MISSING_WEEK_OR_DATES -> R.string.plan_import_error_missing_week
                        PlanParseError.NO_DAYS -> R.string.plan_import_error_no_days
                    }
                    _snackbarMessages.trySend(appInstance.getString(msgRes))
                }
            }
        }
    }

    fun confirmReplaceWeek() {
        val pending = pendingReplace.value ?: return
        pendingReplace.value = null
        viewModelScope.launch {
            repository.saveImportedWeek(pending.incomingWeek, pending.normalizedJson)
            selectedWeekKey.value = pending.incomingWeek.weekKey
            _snackbarMessages.trySend(
                appInstance.getString(R.string.plan_replaced_snackbar, pending.incomingWeek.title)
            )
        }
    }

    fun dismissReplaceWeek() {
        pendingReplace.value = null
    }

    fun toggleWorkoutCompleted(weekKey: String, workoutId: String) {
        viewModelScope.launch {
            repository.toggleWorkoutCompleted(weekKey, workoutId)
        }
    }

    fun deleteWeek(weekKey: String, weekTitle: String) {
        viewModelScope.launch {
            repository.deleteWeek(weekKey)
            if (selectedWeekKey.value == weekKey) {
                selectedWeekKey.value = null
            }
            _snackbarMessages.trySend(
                appInstance.getString(R.string.plan_deleted_snackbar, weekTitle)
            )
        }
    }

    private fun pickDefaultWeek(weeks: List<TrainingPlanWeek>): TrainingPlanWeek {
        val today = LocalDate.now(ZoneId.systemDefault())
        val currentWeek = weeks.firstOrNull { week ->
            val start = TrainingPlanParser.parseLocalDateOrNull(week.startDate)
            val end = TrainingPlanParser.parseLocalDateOrNull(week.endDate)
            start != null && end != null && !today.isBefore(start) && !today.isAfter(end)
        }
        return currentWeek ?: weeks.first()
    }
}
