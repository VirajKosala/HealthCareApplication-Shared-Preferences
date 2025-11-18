package com.example.healthcare.ui.habits

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.ProgressBar
import android.widget.ImageButton
import android.widget.ViewSwitcher
import com.google.android.material.checkbox.MaterialCheckBox
import android.widget.LinearLayout
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import android.content.res.ColorStateList
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.healthcare.R
import com.example.healthcare.data.model.Habit

class HabitsAdapter(
    private val onHabitChecked: (Habit, Boolean) -> Unit,
    private val onEdit: (Habit) -> Unit = {},
    private val onDelete: (Habit) -> Unit = {},
    private val showActions: Boolean = true, // edit/delete icons
    private val backgroundColorRes: Int? = null
) : ListAdapter<Habit, HabitsAdapter.HabitViewHolder>(HabitDiffCallback()) {

    private var habits: List<Habit> = emptyList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HabitViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_habit, parent, false)
        return HabitViewHolder(view, onHabitChecked, onEdit, onDelete, showActions, backgroundColorRes)
    }

    override fun onBindViewHolder(holder: HabitViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    fun updateHabits(newHabits: List<Habit>) {
        habits = newHabits
        submitList(habits)
    }

    inner class HabitViewHolder(
        itemView: View,
        private val onHabitChecked: (Habit, Boolean) -> Unit,
        private val onEdit: (Habit) -> Unit,
        private val onDelete: (Habit) -> Unit,
        private val showActions: Boolean,
        private val backgroundColorRes: Int?
    ) : RecyclerView.ViewHolder(itemView) {
        
        private val titleText: TextView = itemView.findViewById(R.id.habitTitle)
        private val descriptionText: TextView = itemView.findViewById(R.id.habitDescription)
        private val progressText: TextView = itemView.findViewById(R.id.habitProgress)
        private val progressBar: ProgressBar = itemView.findViewById(R.id.progressHabit)
        private val btnEdit: ImageButton? = itemView.findViewById(R.id.btnEdit)
        private val btnDelete: ImageButton? = itemView.findViewById(R.id.btnDelete)
        private val actionsBar: LinearLayout? = itemView.findViewById(R.id.habitActions)
        private val habitCheck: MaterialCheckBox? = itemView.findViewById(R.id.habitCheck)
        private val statusText: TextView? = itemView.findViewById(R.id.habitStatus)
        private val leftStripe: View = itemView.findViewById(R.id.leftStripe)
        private val card: CardView? = itemView as? CardView
        
        fun bind(habit: Habit) {
            titleText.text = habit.title
            
            if (!habit.description.isNullOrEmpty()) {
                descriptionText.text = habit.description
                descriptionText.visibility = View.VISIBLE
            } else {
                descriptionText.visibility = View.GONE
            }

            // Update card background if requested
            backgroundColorRes?.let { colorRes ->
                val color = ContextCompat.getColor(itemView.context, colorRes)
                card?.setCardBackgroundColor(color)
            }

            // Choose accent color: blue for Water Intake, green otherwise
            val isWater = habit.title.contains("water", ignoreCase = true)
            val blue = ContextCompat.getColor(itemView.context, R.color.water_blue)
            val green = ContextCompat.getColor(itemView.context, R.color.brand_green)
            val accent = if (isWater) blue else green

            // Apply accent to stripe, checkbox and progress label
            leftStripe.setBackgroundColor(accent)
            habitCheck?.buttonTintList = ColorStateList.valueOf(accent)
            progressText.setTextColor(accent)

            // Update progress display
            if (habit.targetCount > 1) {
                val progress = (habit.currentCount.toFloat() / habit.targetCount * 100).toInt()
                progressText.text = "${habit.currentCount}/${habit.targetCount}"
                progressBar.progress = progress
                progressBar.progressTintList = ColorStateList.valueOf(accent)
                progressBar.visibility = View.VISIBLE
                progressText.visibility = View.VISIBLE
            } else {
                progressBar.visibility = View.GONE
                progressText.visibility = View.GONE
            }

            // Checkbox: visible only when actions are shown (Habits screen). Hidden on Home.
            habitCheck?.apply {
                if (showActions) {
                    visibility = View.VISIBLE
                    isChecked = habit.isCompleted
                    setOnCheckedChangeListener { _, isChecked ->
                        onHabitChecked(habit, isChecked)
                    }
                } else {
                    visibility = View.GONE
                    setOnCheckedChangeListener(null)
                }
            }

            // Status label: show on Home (no actions), hide on Habits screen
            statusText?.apply {
                if (showActions) {
                    visibility = View.GONE
                } else {
                    visibility = View.VISIBLE
                    if (habit.isCompleted) {
                        text = itemView.context.getString(R.string.completed)
                        setTextColor(ContextCompat.getColor(itemView.context, R.color.colorSuccess))
                    } else {
                        text = itemView.context.getString(R.string.pending)
                        setTextColor(ContextCompat.getColor(itemView.context, R.color.danger_red))
                    }
                }
            }

            // Toggle completion on item click only when actions are shown (Habits screen)
            if (showActions) {
                itemView.isClickable = true
                itemView.isFocusable = true
                itemView.setOnClickListener {
                    onHabitChecked(habit, !habit.isCompleted)
                }
            } else {
                itemView.isClickable = false
                itemView.isFocusable = false
                itemView.setOnClickListener(null)
            }

            // Actions visibility (edit/delete)
            val actionsVisibility = if (showActions) View.VISIBLE else View.GONE
            actionsBar?.visibility = actionsVisibility
            btnEdit?.visibility = actionsVisibility
            btnDelete?.visibility = actionsVisibility

            btnEdit?.setOnClickListener { onEdit(habit) }
            btnDelete?.setOnClickListener { onDelete(habit) }
        }
    }
}

class HabitDiffCallback : DiffUtil.ItemCallback<Habit>() {
    override fun areItemsTheSame(oldItem: Habit, newItem: Habit): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Habit, newItem: Habit): Boolean {
        return oldItem == newItem
    }
}

