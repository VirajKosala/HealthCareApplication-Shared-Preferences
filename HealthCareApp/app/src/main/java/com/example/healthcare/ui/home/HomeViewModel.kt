package com.example.healthcare.ui.home

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.healthcare.data.model.Habit
import com.example.healthcare.data.model.Mood
import com.example.healthcare.data.repository.HealthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: HealthRepository
) : ViewModel() {

    private val _todayHabits = MutableLiveData<List<Habit>>()
    val todayHabits: LiveData<List<Habit>> = _todayHabits

    private val _waterIntake = MutableLiveData<Int>()
    val waterIntake: LiveData<Int> = _waterIntake

    private val _stepsCount = MutableLiveData<Int>()
    val stepsCount: LiveData<Int> = _stepsCount

    private val _isTrackingSteps = MutableLiveData<Boolean>(false)
    val isTrackingSteps: LiveData<Boolean> = _isTrackingSteps

    private val _navigateToHabits = MutableLiveData<Boolean>()
    val navigateToHabits: LiveData<Boolean> = _navigateToHabits

    private val _showMoodNoteDialog = MutableLiveData<Boolean>()
    val showMoodNoteDialog: LiveData<Boolean> = _showMoodNoteDialog

    init {
        loadTodayHabits()
        loadWaterIntake()
        loadSteps()
    }

    private fun loadTodayHabits() {
        viewModelScope.launch {
            _todayHabits.value = repository.getTodayHabits()
        }
    }

    private fun loadWaterIntake() {
        viewModelScope.launch {
            _waterIntake.value = repository.getTodayWaterIntake()
        }
    }

    private fun loadSteps() {
        viewModelScope.launch {
            _stepsCount.value = repository.getTodaySteps()
        }
    }

    fun onAddWater() {
        val current = _waterIntake.value ?: 0
        _waterIntake.value = current + 1
        repository.saveWaterIntake(current + 1)
    }

    fun onRemoveWater() {
        val current = _waterIntake.value ?: 0
        val updated = (current - 1).coerceAtLeast(0)
        _waterIntake.value = updated
        repository.saveWaterIntake(updated)
    }

    fun onStepsToggle() {
        _isTrackingSteps.value = !(_isTrackingSteps.value ?: false)
        if (_isTrackingSteps.value == false) {
            // Save steps when stopping tracking
            _stepsCount.value?.let { repository.saveSteps(it) }
        }
    }

    fun onStepsUpdated(steps: Int) {
        _stepsCount.value = steps
    }

    fun onHabitChecked(habit: Habit, isChecked: Boolean) {
        val currentHabits = _todayHabits.value?.toMutableList() ?: return
        val index = currentHabits.indexOfFirst { it.id == habit.id }
        if (index != -1) {
            val updatedHabit = habit.copy(isCompleted = isChecked)
            currentHabits[index] = updatedHabit
            _todayHabits.value = currentHabits
            repository.saveHabits(currentHabits)
        }
    }

    fun onViewAllHabits() {
        _navigateToHabits.value = true
        _navigateToHabits.value = false
    }

    fun onMoodSelected(mood: String) {
        _showMoodNoteDialog.value = true
    }

    fun onMoodNoteSubmitted(note: String, mood: String) {
        val moodEntry = Mood(
            id = UUID.randomUUID().toString(),
            mood = mood,
            note = note,
            timestamp = System.currentTimeMillis()
        )
        repository.saveMood(moodEntry)
        _showMoodNoteDialog.value = false
    }

    fun onMoodNoteCancelled() {
        _showMoodNoteDialog.value = false
    }
}

