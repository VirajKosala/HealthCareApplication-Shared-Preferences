package com.example.healthcare.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.healthcare.data.model.Habit
import com.example.healthcare.data.model.Mood
import com.example.healthcare.data.model.WaterIntake
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.*

class HealthRepository(private val context: Context) {
    private val sharedPref: SharedPreferences = 
        context.getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
    private val gson = Gson()
    
    // Habit related functions
    fun saveHabits(habits: List<Habit>) {
        val json = gson.toJson(habits)
        sharedPref.edit().putString("habits", json).apply()
    }
    
    fun getHabits(): List<Habit> {
        val json = sharedPref.getString("habits", null)
        return if (json != null) {
            val type = object : TypeToken<List<Habit>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } else {
            emptyList()
        }
    }

    fun getTodayHabits(): List<Habit> {
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        
        return getHabits().filter { habit ->
            val habitDate = Calendar.getInstance().apply { timeInMillis = habit.date }.apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            habitDate == today
        }
    }
    
    // Water Intake functions
    fun saveWaterIntake(amount: Int) {
        val today = getTodayKey()
        sharedPref.edit().putInt("water_$today", amount).apply()
    }
    
    fun getTodayWaterIntake(): Int {
        val today = getTodayKey()
        return sharedPref.getInt("water_$today", 0)
    }
    
    // Steps functions
    fun saveSteps(steps: Int) {
        val today = getTodayKey()
        sharedPref.edit().putInt("steps_$today", steps).apply()
    }
    
    fun getTodaySteps(): Int {
        val today = getTodayKey()
        return sharedPref.getInt("steps_$today", 0)
    }
    
    // Mood related functions
    fun saveMood(mood: Mood) {
        val moods = getMoods().toMutableList()
        moods.add(mood)
        val json = gson.toJson(moods)
        sharedPref.edit().putString("moods", json).apply()
    }
    
    fun getMoods(): List<Mood> {
        val json = sharedPref.getString("moods", null)
        return if (json != null) {
            val type = object : TypeToken<List<Mood>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } else {
            emptyList()
        }
    }
    
    private fun getTodayKey(): String {
        val calendar = Calendar.getInstance()
        return "${calendar.get(Calendar.YEAR)}_${calendar.get(Calendar.MONTH) + 1}_${calendar.get(Calendar.DAY_OF_MONTH)}"
    }
}

