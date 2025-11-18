package com.example.healthcare.ui.habits

import android.app.TimePickerDialog
import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthcare.R
import com.example.healthcare.data.model.Habit
import com.example.healthcare.ui.base.BaseFragment
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Calendar
import java.util.UUID

class HabitsFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_habits
    override val titleRes: Int = R.string.title_habits

    private lateinit var list: androidx.recyclerview.widget.RecyclerView
    private lateinit var adapter: HabitsAdapter

    private val prefsName = "ayubo_prefs"
    private val keyHabits = "habits_json"

    private enum class Filter { PENDING, COMPLETED }
    private var currentFilter: Filter = Filter.PENDING

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        list = view.findViewById(R.id.habitsList)
        adapter = HabitsAdapter(
            onHabitChecked = { habit, isChecked ->
                // Toggle completion
                val current = loadHabits().toMutableList()
                val idx = current.indexOfFirst { it.id == habit.id }
                if (idx >= 0) {
                    val updated = current[idx].copy(isCompleted = isChecked)
                    current[idx] = updated
                    saveHabits(current)
                    refreshList()
                }
            },
            onEdit = { habit -> showEditHabitDialog(habit) },
            onDelete = { habit -> confirmDelete(habit) }
        )
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        // Setup filter toggle (default Pending)
        val toggle: View? = view.findViewById(R.id.habitsFilterGroup)
        val btnPending: com.google.android.material.button.MaterialButton? = view.findViewById(R.id.btnPending)
        val btnCompleted: com.google.android.material.button.MaterialButton? = view.findViewById(R.id.btnCompleted)
        if (toggle is com.google.android.material.button.MaterialButtonToggleGroup) {
            // default selection
            toggle.check(R.id.btnPending)
            toggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (!isChecked) return@addOnButtonCheckedListener
                currentFilter = if (checkedId == R.id.btnCompleted) Filter.COMPLETED else Filter.PENDING
                refreshList()
            }
        }

        // Load and render
        refreshList()

        view.findViewById<View>(R.id.addHabitButton)?.setOnClickListener {
            showAddHabitDialog()
        }
    }

    private fun refreshList() {
        val all = loadHabits()
        val pending = all.count { !it.isCompleted }
        val completed = all.count { it.isCompleted }
        // update button texts with counts
        view?.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnPending)?.text = "Pending ($pending)"
        view?.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnCompleted)?.text = "Completed ($completed)"

        val filtered = when (currentFilter) {
            Filter.PENDING -> all.filter { !it.isCompleted }
            Filter.COMPLETED -> all.filter { it.isCompleted }
        }
        adapter.updateHabits(filtered)
    }

    private fun confirmDelete(habit: Habit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_habit_title)
            .setMessage(R.string.delete_habit_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete_habit_confirm) { _, _ ->
                val current = loadHabits().toMutableList()
                val updated = current.filter { it.id != habit.id }
                saveHabits(updated)
                refreshList()
            }
            .show()
    }

    private fun showEditHabitDialog(habit: Habit) {
        val ctx = requireContext()
        val green = ContextCompat.getColor(ctx, R.color.brand_green)
        val textColor = ContextCompat.getColor(ctx, android.R.color.black)
        val chipUnchecked = ContextCompat.getColor(ctx, android.R.color.darker_gray)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 16)
        }

        fun addOutlinedField(hint: String, inputType: Int = android.text.InputType.TYPE_CLASS_TEXT): Pair<TextInputLayout, TextInputEditText> {
            val til = TextInputLayout(ctx, null, com.google.android.material.R.attr.textInputStyle).apply {
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
                setBoxCornerRadii(16f, 16f, 16f, 16f)
                setBoxStrokeColor(green)
                hintTextColor = ColorStateList.valueOf(green)
            }
            val et = TextInputEditText(til.context).apply {
                this.hint = hint
                this.inputType = inputType
                setTextColor(textColor)
            }
            til.addView(et)
            container.addView(til)
            return til to et
        }

        val (nameTil, nameEt) = addOutlinedField("Habit name")
        nameEt.setText(habit.title)
        val (_, descEt) = addOutlinedField("Description (optional)")
        descEt.setText(habit.description)

        val alarmLabel = TextView(ctx).apply {
            text = "Alarm time"
            setTextColor(textColor)
            textSize = 14f
        }
        container.addView(alarmLabel)
        val alarmBtn = com.google.android.material.button.MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setTextColor(green)
            strokeColor = ColorStateList.valueOf(green)
            strokeWidth = 2
            cornerRadius = 16
            text = habit.reminderTimeMillis?.let { millis ->
                val minutes = (millis / 60_000L).toInt()
                String.format("%02d:%02d", minutes / 60, minutes % 60)
            } ?: "Set alarm time"
        }
        container.addView(alarmBtn)

        val repeatLabel = TextView(ctx).apply {
            text = "Repeat on"
            setTextColor(textColor)
            textSize = 14f
        }
        container.addView(repeatLabel)

        val days = listOf("S", "M", "T", "W", "T", "F", "S")
        val chipGroup = ChipGroup(ctx).apply { isSingleSelection = false }
        val chipBg = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green, 0xFFEFEFEF.toInt())
        )
        val chipStroke = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green, chipUnchecked)
        )
        val dayChips = days.mapIndexed { idx, d ->
            Chip(ctx).apply {
                text = d
                isCheckable = true
                chipBackgroundColor = chipBg
                chipStrokeWidth = 2f
                chipStrokeColor = chipStroke
                setTextColor(textColor)
                isChecked = habit.repeatDays.contains(idx)
                tag = idx
            }
        }
        dayChips.forEach { chipGroup.addView(it) }
        container.addView(chipGroup)

        val cal = Calendar.getInstance()
        var reminderMillis: Long? = habit.reminderTimeMillis
        alarmBtn.setOnClickListener {
            val presetHour: Int
            val presetMinute: Int
            if (reminderMillis != null) {
                val minutes = (reminderMillis!! / 60_000L).toInt()
                presetHour = minutes / 60
                presetMinute = minutes % 60
            } else {
                presetHour = cal.get(Calendar.HOUR_OF_DAY)
                presetMinute = cal.get(Calendar.MINUTE)
            }
            TimePickerDialog(ctx, { _, hourOfDay, minute ->
                reminderMillis = (hourOfDay * 60L + minute) * 60_000L
                alarmBtn.text = String.format("%02d:%02d", hourOfDay, minute)
            }, presetHour, presetMinute, true).show()
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Edit Habit")
            .setView(container)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(green)
            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(green)

            val btn = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            btn.setOnClickListener {
                val name = nameEt.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    nameTil.error = "Name is required"
                    return@setOnClickListener
                } else {
                    nameTil.error = null
                }
                val desc = descEt.text?.toString()?.trim().orEmpty()
                val repeats = dayChips.filter { it.isChecked }.map { it.tag as Int }
                val updated = habit.copy(
                    title = name,
                    description = desc,
                    repeatDays = repeats,
                    reminderTimeMillis = reminderMillis
                )
                val current = loadHabits().toMutableList()
                val idx = current.indexOfFirst { it.id == updated.id }
                if (idx >= 0) {
                    current[idx] = updated
                    saveHabits(current)
                    refreshList()
                }
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showAddHabitDialog() {
        val ctx = requireContext()
        val green = ContextCompat.getColor(ctx, R.color.brand_green)
        val textColor = ContextCompat.getColor(ctx, android.R.color.black)
        val chipUnchecked = ContextCompat.getColor(ctx, android.R.color.darker_gray)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 16)
        }

        fun addOutlinedField(hint: String, inputType: Int = android.text.InputType.TYPE_CLASS_TEXT): Pair<TextInputLayout, TextInputEditText> {
            val til = TextInputLayout(ctx, null, com.google.android.material.R.attr.textInputStyle).apply {
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
                setBoxCornerRadii(16f, 16f, 16f, 16f)
                setBoxStrokeColor(green)
                hintTextColor = ColorStateList.valueOf(green)
            }
            val et = TextInputEditText(til.context).apply {
                this.hint = hint
                this.inputType = inputType
                setTextColor(textColor)
            }
            til.addView(et)
            container.addView(til)
            return til to et
        }

        val (nameTil, nameEt) = addOutlinedField("Habit name")
        val (_, descEt) = addOutlinedField("Description (optional)")

        // Alarm time picker (replaces numeric target field)
        val alarmLabel = TextView(ctx).apply {
            text = "Alarm time"
            setTextColor(textColor)
            textSize = 14f
        }
        container.addView(alarmLabel)
        val alarmBtn = com.google.android.material.button.MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Set alarm time"
            setTextColor(green)
            strokeColor = ColorStateList.valueOf(green)
            strokeWidth = 2
            cornerRadius = 16
        }
        container.addView(alarmBtn)

        // Repeat on (styled chips)
        val repeatLabel = TextView(ctx).apply {
            text = "Repeat on"
            setTextColor(textColor)
            textSize = 14f
        }
        container.addView(repeatLabel)

        val days = listOf("S", "M", "T", "W", "T", "F", "S")
        val chipGroup = ChipGroup(ctx).apply { isSingleSelection = false }
        val chipBg = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green, 0xFFEFEFEF.toInt())
        )
        val chipStroke = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green, chipUnchecked)
        )
        val dayChips = days.mapIndexed { idx, d ->
            Chip(ctx).apply {
                text = d
                isCheckable = true
                chipBackgroundColor = chipBg
                chipStrokeWidth = 2f
                chipStrokeColor = chipStroke
                setTextColor(textColor)
                tag = idx // 0..6
            }
        }
        dayChips.forEach { chipGroup.addView(it) }
        container.addView(chipGroup)

        val cal = Calendar.getInstance()
        var reminderMillis: Long? = null
        alarmBtn.setOnClickListener {
            TimePickerDialog(ctx, { _, hourOfDay, minute ->
                reminderMillis = (hourOfDay * 60L + minute) * 60_000L
                alarmBtn.text = String.format("%02d:%02d", hourOfDay, minute)
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Add Habit")
            .setView(container)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            // Tint action buttons to green to match theme
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(green)
            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(green)

            val btn = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            btn.setOnClickListener {
                val name = nameEt.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    nameTil.error = "Name is required"
                    return@setOnClickListener
                } else {
                    nameTil.error = null
                }
                val desc = descEt.text?.toString()?.trim().orEmpty()
                val target = 1 // default when using a specific alarm time
                val repeats = dayChips.filter { it.isChecked }.map { it.tag as Int }
                val newHabit = Habit(
                    id = UUID.randomUUID().toString(),
                    title = name,
                    description = desc,
                    targetCount = target,
                    repeatDays = repeats,
                    reminderTimeMillis = reminderMillis
                )
                val current = loadHabits().toMutableList()
                current.add(0, newHabit)
                saveHabits(current)
                refreshList()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun loadHabits(): List<Habit> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val json = prefs.getString(keyHabits, null) ?: return emptyList()
        val type = object : TypeToken<List<Habit>>() {}.type
        return runCatching { Gson().fromJson<List<Habit>>(json, type) }.getOrElse { emptyList() }
    }

    private fun saveHabits(list: List<Habit>) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit().putString(keyHabits, Gson().toJson(list)).apply()
    }
}

