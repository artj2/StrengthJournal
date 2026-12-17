package com.strengthjournal.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.strengthjournal.app.StrengthJournalApplication
import com.strengthjournal.app.domain.model.PlanDay
import com.strengthjournal.app.domain.model.PlanUnits
import com.strengthjournal.app.domain.model.PlannedWorkout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlanWorkoutDetailUiState(
    val isLoading: Boolean = true,
    val day: PlanDay? = null,
    val workout: PlannedWorkout? = null,
    val units: PlanUnits = PlanUnits(),
    val isCompleted: Boolean = false
)

class PlanWorkoutDetailViewModel(
    application: Application,
    private val weekKey: String,
    private val dayDate: String,
    private val workoutIndex: Int
) : AndroidViewModel(application) {

    private val repository = (application as StrengthJournalApplication).trainingPlanRepository

    val uiState: StateFlow<PlanWorkoutDetailUiState> = repository.observeWeek(weekKey)
        .map { week ->
            if (week == null) {
                PlanWorkoutDetailUiState(isLoading = false)
            } else {
                val day = week.days.firstOrNull { it.date == dayDate }
                val workout = day?.workouts?.firstOrNull { it.indexInDay == workoutIndex }
                PlanWorkoutDetailUiState(
                    isLoading = false,
                    day = day,
                    workout = workout,
                    units = week.units,
                    isCompleted = workout != null && workout.id in week.completedWorkoutIds
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PlanWorkoutDetailUiState()
        )

    fun toggleCompleted() {
        val workout = uiState.value.workout ?: return
        viewModelScope.launch {
            repository.toggleWorkoutCompleted(weekKey, workout.id)
        }
    }

    class Factory(
        private val application: Application,
        private val weekKey: String,
        private val dayDate: String,
        private val workoutIndex: Int
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlanWorkoutDetailViewModel(application, weekKey, dayDate, workoutIndex) as T
        }
    }
}
