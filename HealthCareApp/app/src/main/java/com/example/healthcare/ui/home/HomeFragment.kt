package com.example.healthcare.ui.home

import android.content.Context
import android.os.Build
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import android.text.InputFilter
import android.text.Spanned
import androidx.core.widget.doOnTextChanged
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.bottomnavigation.BottomNavigationView
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthcare.R
import com.example.healthcare.data.model.Habit
import com.example.healthcare.databinding.FragmentHomeBinding
import com.example.healthcare.ui.base.BaseFragment
import com.example.healthcare.ui.habits.HabitsAdapter
import com.example.healthcare.ui.steps.StepCounterManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.badge.BadgeDrawable
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.AndroidEntryPoint
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import androidx.navigation.fragment.findNavController
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date

@AndroidEntryPoint
class HomeFragment : BaseFragment() {

    override val layoutRes = R.layout.fragment_home
    override val titleRes = R.string.app_name

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    
    private val viewModel: HomeViewModel by viewModels()
    private lateinit var habitsAdapter: HabitsAdapter
    
    private val defaultStepsGoal = 1000
    private val prefsName = "ayubo_prefs"
    private val keyWaterMl = "water_ml"
    private val keyWaterDailyGoalMl = "water_daily_goal_ml"
    private val cupMl = 500
    private val keyLastMood = "last_mood"
    private val keyLastMoodTime = "last_mood_time"
    
    private val keyHabits = "habits_json"
    private val keyWaterHistory = "water_history_json"
    private val keyStepsGoal = "steps_goal"

    // Date strip updates
    private var dateChangeReceiver: BroadcastReceiver? = null

    // Step counter manager for automatic tracking
    private var stepCounterManager: StepCounterManager? = null
    private val requestActivityRecPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startStepCounter()
    }

    override fun onStart() {
        super.onStart()
        // Listen for date/time changes to update selection at 00:00
        if (dateChangeReceiver == null) {
            dateChangeReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    when (intent?.action) {
                        Intent.ACTION_DATE_CHANGED,
                        Intent.ACTION_TIME_CHANGED,
                        Intent.ACTION_TIMEZONE_CHANGED -> refreshDateStrip()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        requireContext().registerReceiver(dateChangeReceiver, filter)
    }

    override fun onStop() {
        super.onStop()
        try { requireContext().unregisterReceiver(dateChangeReceiver) } catch (_: Exception) {}
    }

    // ----------------------
    // Mood pie chart (daily)
    // ----------------------
    private fun refreshMoodPieChartForToday() {
        val view = view ?: return
        val pie = view.findViewById<com.example.healthcare.ui.widgets.MoodPieChartView>(R.id.moodPieChart) ?: return
        val finalMap = computeTodayMoodMap()
        if (finalMap.isEmpty()) {
            pie.setData(mapOf("HAPPY" to 1f, "NEUTRAL" to 0f, "SAD" to 0f, "ANGRY" to 0f, "TIRED" to 0f))
        } else {
            pie.setData(finalMap)
        }
    }

    private fun computeTodayMoodMap(): Map<String, Float> {
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("mood_entries_json", null)
        val type = object : com.google.gson.reflect.TypeToken<List<com.example.healthcare.data.model.Mood>>() {}.type
        val list: List<com.example.healthcare.data.model.Mood> = if (json.isNullOrEmpty()) emptyList() else try {
            com.google.gson.Gson().fromJson<List<com.example.healthcare.data.model.Mood>>(json, type) ?: emptyList()
        } catch (_: Exception) { emptyList() }

        val sdf = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
        val todayKey = sdf.format(java.util.Date())
        val today = list.filter { sdf.format(java.util.Date(it.timestamp)) == todayKey }

        val counts = mutableMapOf(
            "HAPPY" to 0f,
            "NEUTRAL" to 0f,
            "SAD" to 0f,
            "ANGRY" to 0f,
            "TIRED" to 0f
        )
        val otherCounts = mutableMapOf<String, Float>() // key is emoji (e.g., "🙂")
        today.forEach { m ->
            val up = m.mood.uppercase(java.util.Locale.getDefault())
            if (counts.containsKey(up)) {
                counts[up] = counts.getValue(up) + 1f
            } else if (up.startsWith("OTHER:")) {
                val idx = m.mood.indexOf(":")
                if (idx >= 0 && idx + 1 < m.mood.length) {
                    val emoji = m.mood.substring(idx + 1)
                    otherCounts[emoji] = (otherCounts[emoji] ?: 0f) + 1f
                }
            }
        }
        val finalMap = counts + otherCounts
        return finalMap.filterValues { it > 0f }
    }

    // Steps chart moved to its own screen

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHomeBinding.bind(view)
        
        setupViews()
        setupClickListeners()
        setupObservers()
        updateGreeting()
        setupHabitsList()
        refreshTodayHabits()
        refreshWaterFromPrefs()
        // Update compact date card (Asia/Colombo)
        updateColomboDateCard()
        // Setup Sun-Sat date pills and select today
        setupDateStrip()
        // Initialize mood of the day card
        updateTodayMoodCard()
        
        // Init step manager and hide manual toggle button (auto-tracking)
        stepCounterManager = StepCounterManager(requireContext()) { steps ->
            viewModel.onStepsUpdated(steps)
        }
        binding.stepsToggleButton.isVisible = false

        // Prefill target steps input with current goal
        val currentGoal = getStepsGoal()
        binding.stepsGoalInput.setText(currentGoal.toString())
        // Also set current goal label
        binding.stepsGoalText.text = getString(R.string.steps_goal_format, currentGoal)
        // Disallow values outside 1,000..1,000,000 while typing
        val rangeFilter = object : InputFilter {
            override fun filter(
                source: CharSequence?, start: Int, end: Int,
                dest: Spanned?, dstart: Int, dend: Int
            ): CharSequence? {
                val newText = StringBuilder(dest ?: "").apply {
                    replace(dstart, dend, source?.subSequence(start, end)?.toString() ?: "")
                }.toString()
                if (newText.isEmpty()) return null // allow clearing
                // Disallow leading zero as the very first character
                if (newText.length >= 1 && newText[0] == '0') return ""
                // Maximum 7 digits -> up to 1,000,000
                if (newText.length > 7) return ""
                // Allow intermediate typing until 3 digits (so user can reach 1000)
                if (newText.length < 4) return null
                val value = newText.toIntOrNull() ?: return ""
                if (value > 1_000_000) return ""
                return null
            }
        }
        binding.stepsGoalInput.filters = arrayOf(InputFilter.LengthFilter(7), rangeFilter)
        // Live validation error under the field
        binding.stepsGoalInput.doOnTextChanged { text, _, _, _ ->
            val str = text?.toString()?.trim().orEmpty()
            val layout = binding.stepsGoalInputLayout
            if (str.isEmpty()) {
                layout.error = null
                return@doOnTextChanged
            }
            val value = str.toIntOrNull()
            layout.error = when {
                value == null -> "Numbers only"
                value < 1000 -> "Enter at least 1,000"
                value > 1_000_000 -> "Enter at most 1,000,000"
                else -> null
            }
        }

        // Open full Steps chart screen
        binding.btnOpenStepsChart.setOnClickListener {
            findNavController().navigate(R.id.navigation_steps_chart)
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh in case habits changed on the Habits screen
        refreshTodayHabits()
        // Also refresh water intake from SharedPreferences (synced with Water Level page)
        refreshWaterFromPrefs()
        refreshWaterChart()
        // Ensure steps start at 0 on a new day (and small card shows 0 until we store today's steps)
        resetStepsIfNewDay()
        // Update notification bell badge count
        updateBellBadge()
        // Update compact date card when returning to Home
        updateColomboDateCard()
        // Update greeting to reflect any name change from Profile screen
        updateGreeting()
        // Start step counter automatically if permission is granted
        ensureActivityRecognitionPermissionAndStart()
        // Steps chart is now on a dedicated screen
        // Refresh mood pie chart for today
        refreshMoodPieChartForToday()
        // Refresh mood of the day card
        updateTodayMoodCard()
    }
    
    private fun setupObservers() {
        viewModel.todayHabits.observe(viewLifecycleOwner) { habits ->
            val list = habits ?: emptyList()
            // Keep observer, but our own refresh will supply up-to-date SharedPreferences data
            habitsAdapter.submitList(list)
            binding.emptyState.isVisible = list.isEmpty()
        }

        viewModel.waterIntake.observe(viewLifecycleOwner) { intake ->
            updateWaterIntake(intake ?: 0)
        }

        viewModel.stepsCount.observe(viewLifecycleOwner) { steps ->
            updateSteps(steps ?: 0)
        }

        viewModel.isTrackingSteps.observe(viewLifecycleOwner) { isTracking ->
            updateStepTrackingUI(isTracking == true)
        }

        viewModel.navigateToHabits.observe(viewLifecycleOwner) { shouldNavigate ->
            if (shouldNavigate == true) {
                // Navigate to habits screen
                // TODO: implement navigation when NavController is available
            }
        }

        viewModel.showMoodNoteDialog.observe(viewLifecycleOwner) { show ->
            if (show == true) {
                // Show mood note dialog
                showMoodNoteDialog()
            }
        }
    }

    private fun setupViews() {
        setToolbarTitle("")
        
        // Setup habits RecyclerView
        habitsAdapter = HabitsAdapter(
            onHabitChecked = { habit, isChecked ->
                // Toggle completion and persist, then refresh today's list
                val current = loadAllHabits().toMutableList()
                val idx = current.indexOfFirst { it.id == habit.id }
                if (idx >= 0) {
                    current[idx] = current[idx].copy(isCompleted = isChecked)
                    saveHabits(current)
                    refreshTodayHabits()
                }
            },
            showActions = false,
            backgroundColorRes = R.color.brand_green_light
        )
        
        binding.habitsRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = habitsAdapter
        }

        // Hide water add/remove on Home (managed on Water Level page)
        binding.addWaterButton.isVisible = false
        binding.removeWaterButton.isVisible = false
    }

    // ----------------------
    // Date strip (Sun–Sat)
    // ----------------------
    private fun setupDateStrip() {
        refreshDateStrip()
        // Optional: allow tapping to visually select a day
        val cards = getWeekCards()
        cards.forEachIndexed { index, card ->
            card?.setOnClickListener { highlightIndex(index) }
        }
    }

    private fun refreshDateStrip() {
        val tz = java.util.TimeZone.getDefault()
        val today = java.util.Calendar.getInstance(tz)
        populateWeek(today)
    }

    private fun populateWeek(today: java.util.Calendar) {
        val ctx = requireContext()
        val brandGreen = androidx.core.content.ContextCompat.getColor(ctx, com.example.healthcare.R.color.brand_green)
        val brandGreenLight = androidx.core.content.ContextCompat.getColor(ctx, com.example.healthcare.R.color.brand_green_light)
        val white = androidx.core.content.ContextCompat.getColor(ctx, android.R.color.white)
        val black = androidx.core.content.ContextCompat.getColor(ctx, android.R.color.black)

        // Start from Sunday of current week
        val cal = today.clone() as java.util.Calendar
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) cal.add(java.util.Calendar.DAY_OF_MONTH, -1)

        val dayNames = arrayOf("Sun","Mon","Tue","Wed","Thu","Fri","Sat")
        val numTvs = arrayOf(
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvSunNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvMonNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvTueNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvWedNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvThuNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvFriNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvSatNum)
        )
        val nameTvs = arrayOf(
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvSunName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvMonName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvTueName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvWedName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvThuName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvFriName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvSatName)
        )
        val cards = getWeekCards()

        for (i in 0 until 7) {
            val nameTv = nameTvs[i]
            val numTv = numTvs[i]
            val c = cards[i]
            nameTv?.text = dayNames[i]
            numTv?.text = cal.get(java.util.Calendar.DAY_OF_MONTH).toString()

            val isToday = sameYMD(cal, today)
            if (c != null) {
                if (isToday) {
                    c.setCardBackgroundColor(brandGreen)
                    c.strokeColor = brandGreen
                } else {
                    c.setCardBackgroundColor(white)
                    c.strokeColor = brandGreenLight
                    c.strokeWidth = 1
                }
            }
            val tColor = if (isToday) white else black
            nameTv?.setTextColor(tColor)
            numTv?.setTextColor(tColor)

            cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
    }

    private fun getWeekCards(): Array<com.google.android.material.card.MaterialCardView?> = arrayOf(
        binding.root.findViewById(com.example.healthcare.R.id.cardSun),
        binding.root.findViewById(com.example.healthcare.R.id.cardMon),
        binding.root.findViewById(com.example.healthcare.R.id.cardTue),
        binding.root.findViewById(com.example.healthcare.R.id.cardWed),
        binding.root.findViewById(com.example.healthcare.R.id.cardThu),
        binding.root.findViewById(com.example.healthcare.R.id.cardFri),
        binding.root.findViewById(com.example.healthcare.R.id.cardSat)
    )

    private fun highlightIndex(index: Int) {
        val ctx = requireContext()
        val brandGreen = androidx.core.content.ContextCompat.getColor(ctx, com.example.healthcare.R.color.brand_green)
        val brandGreenLight = androidx.core.content.ContextCompat.getColor(ctx, com.example.healthcare.R.color.brand_green_light)
        val white = androidx.core.content.ContextCompat.getColor(ctx, android.R.color.white)
        val black = androidx.core.content.ContextCompat.getColor(ctx, android.R.color.black)
        val cards = getWeekCards()
        val nameTvs = arrayOf(
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvSunName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvMonName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvTueName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvWedName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvThuName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvFriName),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvSatName)
        )
        val numTvs = arrayOf(
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvSunNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvMonNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvTueNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvWedNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvThuNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvFriNum),
            binding.root.findViewById<android.widget.TextView>(com.example.healthcare.R.id.tvSatNum)
        )
        for (i in 0 until 7) {
            val selected = i == index
            val c = cards[i]
            val tColor = if (selected) white else black
            if (c != null) {
                if (selected) {
                    c.setCardBackgroundColor(brandGreen)
                    c.strokeColor = brandGreen
                } else {
                    c.setCardBackgroundColor(white)
                    c.strokeColor = brandGreenLight
                    c.strokeWidth = 1
                }
            }
            nameTvs[i]?.setTextColor(tColor)
            numTvs[i]?.setTextColor(tColor)
        }
    }

    private fun sameYMD(a: java.util.Calendar, b: java.util.Calendar): Boolean =
        a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) &&
        a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)

    private fun setupClickListeners() {
        // Water add/remove handled on Water Level page; buttons hidden on Home
        // Navigate to Water Level page when tapping the water card
        binding.waterCard.setOnClickListener {
            activity?.findViewById<BottomNavigationView>(com.example.healthcare.R.id.bottom_navigation)?.selectedItemId = com.example.healthcare.R.id.navigation_steps
        }
        
        binding.stepsToggleButton.setOnClickListener {
            viewModel.onStepsToggle()
        }

        // Open notifications screen from bell and clear badge
        binding.root.findViewById<android.widget.ImageButton>(R.id.notificationButton)?.setOnClickListener {
            val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
            prefs.edit().putInt("notif_count", 0).apply()
            findNavController().navigate(R.id.navigation_notifications)
        }
        
        binding.viewAllHabits.setOnClickListener {
            // Navigate to Habits tab
            activity?.findViewById<BottomNavigationView>(com.example.healthcare.R.id.bottom_navigation)?.selectedItemId = com.example.healthcare.R.id.navigation_habits
        }
        
        // Mood emoji card removed from Home layout

        // Water chart moved to Water Level screen

        // Save target steps
        binding.stepsGoalSaveButton.setOnClickListener {
            val text = binding.stepsGoalInput.text?.toString()?.trim().orEmpty()
            val value = text.toIntOrNull()
            // If current input is invalid, show error and do not save
            val layout = binding.stepsGoalInputLayout
            if (value == null || value < 1000 || value > 1_000_000) {
                layout.error = when {
                    value == null -> "Numbers only"
                    value < 1000 -> "Enter at least 1,000"
                    else -> "Enter at most 1,000,000"
                }
                return@setOnClickListener
            }
            val newGoal = value
            setStepsGoal(newGoal)
            binding.stepsGoalText.text = getString(R.string.steps_goal_format, newGoal)
            // Recompute progress with current steps
            val steps = viewModel.stepsCount.value ?: 0
            binding.stepsProgressBar.progress = (steps.toFloat() / newGoal * 100).toInt().coerceAtMost(100)
            layout.error = null
        }
    }
    
    private fun updateWaterIntake(cups: Int, maxCups: Int) {
        binding.waterIntakeText.text = getString(R.string.water_intake_count, cups, maxCups)
        // Update Home circular ring with real ml and goal
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val goalMl = prefs.getInt(keyWaterDailyGoalMl, 4000).coerceIn(1000, 10000)
        val totalMlNow = prefs.getInt(keyWaterMl, 0).coerceAtLeast(0)
        val ringPct = (totalMlNow.toFloat() / goalMl * 100f).toInt().coerceIn(0, 100)
        // Keep the percent label consistent with the ring percent
        binding.waterPercentHomeText?.text = "$ringPct%"

        // Update new Home water gauge views
        view?.findViewById<com.google.android.material.progressindicator.CircularProgressIndicator?>(R.id.homeWaterRing)?.let { ring ->
            ring.isIndeterminate = false
            ring.setProgress(ringPct, true)
            // Pulse animation to acknowledge update
            ring.animate().cancel()
            ring.scaleX = 0.96f
            ring.scaleY = 0.96f
            ring.alpha = 0.9f
            ring.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(250)
                .start()
        }
        view?.findViewById<com.example.healthcare.ui.widgets.WaterWaveFillView?>(R.id.homeWaterWave)?.setPercentAnimated(ringPct, 1200L)
    }
    // Backward compatibility for any existing observers using only cups
    private fun updateWaterIntake(intake: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val goal = prefs.getInt(keyWaterDailyGoalMl, 4000).coerceIn(1000, 10000)
        val maxCups = (goal / cupMl).coerceAtLeast(1)
        updateWaterIntake(intake.coerceIn(0, maxCups), maxCups)
    }

    private fun refreshWaterFromPrefs() {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val todayKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault()).format(java.util.Date())
        val goal = prefs.getInt(keyWaterDailyGoalMl, 4000).coerceIn(1000, 10000)
        val maxCupsDyn = (goal / cupMl).coerceAtLeast(1)

        // Prefer ml-based storage; on a new day, reset to 0 ml at midnight
        val storedDayMl = prefs.getString("water_ml_day", null)
        val totalMl: Int = if (storedDayMl != todayKey) {
            val ml = 0
            prefs.edit()
                .putString("water_ml_day", todayKey)
                .putInt(keyWaterMl, ml)
                .apply()
            ml
        } else {
            prefs.getInt(keyWaterMl, 0).coerceAtLeast(0)
        }

        val cupsRaw = (totalMl / cupMl).coerceAtLeast(0)
        val cupsDisplay = cupsRaw.coerceIn(0, maxCupsDyn)
        updateWaterIntake(cupsDisplay, maxCupsDyn)
        // Store RAW cups in history so charts can exceed the daily goal
        updateWaterHistory(todayKey, cupsRaw)

        // Update new Home water gauge (ring + wave)
        view?.let { root ->
            val ring = root.findViewById<com.google.android.material.progressindicator.CircularProgressIndicator?>(R.id.homeWaterRing)
            val wave = root.findViewById<com.example.healthcare.ui.widgets.WaterWaveFillView?>(R.id.homeWaterWave)
            val card = root.findViewById<androidx.cardview.widget.CardView?>(R.id.homeWaterCardInner)
            val pctRing = (totalMl.toFloat() / goal * 100f).toInt().coerceIn(0, 100)
            ring?.isIndeterminate = false
            ring?.setProgress(pctRing, true)
            wave?.setPercentAnimated(pctRing, 1200L)

            // Entry animation for the tank card (fade + slight scale-in)
            card?.let {
                if (it.alpha < 0.99f) {
                    it.scaleX = 0.94f
                    it.scaleY = 0.94f
                    it.alpha = 0f
                    it.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(350)
                        .start()
                }
            }
        }
    }
    
    private fun updateSteps(steps: Int) {
        // Baseline logic: sensor gives cumulative count since boot. We subtract today's baseline so display starts at 0.
        val prefsDay = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val todayKey = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault()).format(java.util.Date())
        var baseline = prefsDay.getInt("steps_baseline_" + todayKey, -1)
        if (baseline < 0) {
            // First reading today: set baseline to current cumulative and show 0
            baseline = steps.coerceAtLeast(0)
            prefsDay.edit().putInt("steps_baseline_" + todayKey, baseline).apply()
        }
        val delta = (steps - baseline).coerceAtLeast(0)
        // Persist today's per-day steps for charts and display
        prefsDay.edit().putInt("steps_" + todayKey, delta).apply()

        val formattedSteps = String.format(Locale.getDefault(), "%,d", delta)
        binding.stepsCountText.text = formattedSteps
        val goal = getStepsGoal()
        binding.stepsGoalText.text = getString(R.string.steps_goal_format, goal)
        binding.stepsProgressBar.progress = (delta.toFloat() / goal * 100).toInt().coerceAtMost(100)
    }
    
    private fun updateStepTrackingUI(isTracking: Boolean) {
        binding.stepsToggleButton.text = getString(if (isTracking) R.string.stop_tracking else R.string.start_tracking)
    }
    
    private fun setupHabitsList() {
        // The list will be refreshed from SharedPreferences filtered for today
    }

    private fun updateBellBadge() {
        // No-op to remove the blue badge on the bell icon
        // If a badge had been attached previously, ensure it is not visible
        val bell = binding.root.findViewById<android.widget.ImageButton>(R.id.notificationButton) ?: return
        try {
            val badge = com.google.android.material.badge.BadgeDrawable.create(requireContext()).apply {
                isVisible = false
                number = 0
            }
            com.google.android.material.badge.BadgeUtils.attachBadgeDrawable(badge, bell)
        } catch (_: Throwable) {
            // Safe fallback: ignore if Badge APIs change
        }
    }
    
    private fun updateGreeting() {
        // Generate greeting based on Asia/Colombo time
        val timeZone = TimeZone.getTimeZone("Asia/Colombo")
        val calendar = Calendar.getInstance(timeZone)
        val hour = calendar.get(Calendar.HOUR_OF_DAY)

        val periodRes = when {
            hour in 5..11 -> R.string.good_morning
            hour in 12..16 -> R.string.good_afternoon
            else -> R.string.good_evening // 17:00â€“23:59 and 00:00â€“04:59
        }

        val period = getString(periodRes)
        binding.greetingSmallText.text = getString(R.string.hello_period, period)
        // Prefer Profile name; fallback to Sign-up name; final fallback to "Thisuri"
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val name = prefs.getString("profile_name", null)
            ?: prefs.getString("signup_name", "Thisuri")
            ?: "Thisuri"
        binding.greetingNameText.text = name
    }

    private fun updateColomboDateCard() {
        val root = view ?: return
        val weekdayTv = root.findViewById<TextView?>(R.id.dateWeekday) ?: return
        val dayTv = root.findViewById<TextView?>(R.id.dateDay) ?: return
        val monthYearTv = root.findViewById<TextView?>(R.id.dateMonthYear) ?: return

        val tz = TimeZone.getTimeZone("Asia/Colombo")
        val now = Date()
        val weekday = SimpleDateFormat("EEEE", Locale.getDefault()).apply { timeZone = tz }.format(now)
        val day = SimpleDateFormat("d", Locale.getDefault()).apply { timeZone = tz }.format(now)
        val monthYear = SimpleDateFormat("MMM yyyy", Locale.getDefault()).apply { timeZone = tz }.format(now)

        weekdayTv.text = weekday.uppercase(Locale.getDefault())
        dayTv.text = day
        monthYearTv.text = monthYear.uppercase(Locale.getDefault())
    }

    // Compute and render today's dominant mood with emoji and percentage on the compact card
    private fun updateTodayMoodCard() {
        val root = view ?: return
        val emojiTv = root.findViewById<TextView?>(R.id.moodEmojiText) ?: return
        val nameTv = root.findViewById<TextView?>(R.id.moodNameText) ?: return
        val pctTv = root.findViewById<TextView?>(R.id.moodPercentText) ?: return

        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("mood_entries_json", null)
        val type = object : com.google.gson.reflect.TypeToken<List<com.example.healthcare.data.model.Mood>>() {}.type
        val list: List<com.example.healthcare.data.model.Mood> = if (json.isNullOrEmpty()) emptyList() else try {
            com.google.gson.Gson().fromJson<List<com.example.healthcare.data.model.Mood>>(json, type) ?: emptyList()
        } catch (_: Exception) { emptyList() }

        val sdf = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault())
        val todayKey = sdf.format(java.util.Date())
        val today = list.filter { sdf.format(java.util.Date(it.timestamp)) == todayKey }

        val todayMap = computeTodayMoodMap()
        if (todayMap.isEmpty()) {
            // Fallback to last picked mood if available, otherwise NEUTRAL
            val last = prefs.getString("last_mood", null)?.uppercase(java.util.Locale.getDefault())
            emojiTv.text = emojiForHome(last ?: "NEUTRAL")
            nameTv.text = (last ?: "NEUTRAL")
            pctTv.text = "0%"
            return
        }
        val total = todayMap.values.sum()
        val (topKey, topVal) = todayMap.maxBy { it.value }
        val core = setOf("HAPPY","NEUTRAL","SAD","ANGRY","TIRED")
        if (core.contains(topKey)) {
            emojiTv.text = emojiForHome(topKey)
            nameTv.text = topKey
        } else {
            // topKey is an emoji string from OTHER
            emojiTv.text = topKey
            nameTv.text = "OTHER"
        }
        val pct = (topVal * 100.0 / total).toInt().coerceIn(0, 100)
        pctTv.text = "$pct%"
    }

    private fun mostFrequentOtherEmoji(today: List<com.example.healthcare.data.model.Mood>): String? {
        if (today.isEmpty()) return null
        val counts = mutableMapOf<String, Int>()
        today.forEach { m ->
            val up = m.mood.uppercase(java.util.Locale.getDefault())
            if (up.startsWith("OTHER:")) {
                val idx = m.mood.indexOf(":")
                if (idx >= 0 && idx + 1 < m.mood.length) {
                    val emoji = m.mood.substring(idx + 1)
                    counts[emoji] = (counts[emoji] ?: 0) + 1
                }
            }
        }
        if (counts.isEmpty()) return null
        return counts.maxBy { it.value }.key
    }

    private fun emojiForHome(mood: String): String = when (mood.uppercase(Locale.getDefault())) {
        "HAPPY" -> "😊"
        "NEUTRAL" -> "😐"
        "SAD" -> "😞"
        "ANGRY" -> "😠"
        "TIRED" -> "😴"
        "OTHER" -> "✨"
        else -> "🙂"
    }
    
    private fun showMoodNoteDialog() {
        // Implement mood note dialog
        // When submitted, call viewModel.onMoodNoteSubmitted(note, mood)
        // When cancelled, call viewModel.onMoodNoteCancelled()
    }

    private fun onMoodPick(mood: String) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(keyLastMood, mood)
            .putLong(keyLastMoodTime, System.currentTimeMillis())
            .apply()
        val (title, body) = suggestionFor(mood)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(body)
            .setPositiveButton(android.R.string.ok, null)
            .show()
        // Update pie immediately based on last mood pick
        refreshMoodPieChartForToday()
        // Also refresh mood card
        updateTodayMoodCard()
    }

    private fun suggestionFor(mood: String): Pair<String, String> = when (mood) {
        "HAPPY" -> "😊 Happy" to "You're feeling great today! Keep the good vibes going — how about a short walk, listening to your favorite song, or a 5-minute meditation to recharge even more?"
        "NEUTRAL" -> "😐 Neutral" to "📝 Feeling in the middle? That's okay. Try jotting down a quick thought in your journal or take a few deep breaths to reset your mind."
        "SAD" -> "😞 Sad" to "💙 It's okay to have tough days. Take a moment for slow breathing, read an uplifting quote, or reach out to someone you trust — you don't have to go through it alone."
        else -> "" to ""
    }

    private fun refreshTodayHabits() {
        val all = loadAllHabits()
        val todayUser = filterForToday(all)

        // --- Auto Habits: Water & Steps ---
        val auto = mutableListOf<com.example.healthcare.data.model.Habit>()

        // Water: compute current cups and daily goal (cups)
        run {
            val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            val todayKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.getDefault()).format(java.util.Date())
            val goalMl = prefs.getInt(keyWaterDailyGoalMl, 4000).coerceIn(1000, 10000)
            val goalCups = (goalMl / cupMl).coerceAtLeast(1)
            val storedDay = prefs.getString("water_ml_day", null)
            val currentMl = if (storedDay == todayKey) prefs.getInt(keyWaterMl, 0).coerceAtLeast(0) else 0
            val currentCups = (currentMl / cupMl).coerceAtLeast(0)
            val completed = currentCups >= goalCups
            auto += com.example.healthcare.data.model.Habit(
                id = "sys_water",
                title = getString(R.string.water_intake),
                description = getString(R.string.water_intake_count, currentCups.coerceAtMost(goalCups), goalCups),
                targetCount = goalCups,
                currentCount = currentCups.coerceAtMost(goalCups),
                isCompleted = completed,
                repeatDays = emptyList(),
                reminderTimeMillis = null
            )
        }

        // Steps: read today's steps and goal
        run {
            val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
            val sdf = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault())
            val todayKey = sdf.format(java.util.Date())
            val stepsToday = prefs.getInt("steps_" + todayKey, 0).coerceAtLeast(0)
            val goal = getStepsGoal()
            val completed = stepsToday >= goal
            auto += com.example.healthcare.data.model.Habit(
                id = "sys_steps",
                title = getString(R.string.daily_steps),
                description = getString(R.string.steps_goal_format, goal),
                targetCount = goal,
                currentCount = stepsToday.coerceAtMost(goal),
                isCompleted = completed,
                repeatDays = emptyList(),
                reminderTimeMillis = null
            )
        }

        // Merge auto + user's for today; show auto first
        val todayCombined = auto + todayUser
        habitsAdapter.submitList(todayCombined)
        binding.emptyState.isVisible = todayCombined.isEmpty()
    }

    // Chart moved to Water Level screen; keep stub to avoid references
    private fun refreshWaterChart() { /* no-op */ }

    private fun updateWaterHistory(dayKey: String, cups: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val type = object : TypeToken<MutableMap<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val map: MutableMap<String, Int> = if (json.isNullOrEmpty()) {
            mutableMapOf()
        } else {
            try {
                Gson().fromJson<MutableMap<String, Int>>(json, type) ?: mutableMapOf()
            } catch (_: Exception) {
                mutableMapOf()
            }
        }
        map[dayKey] = cups
        prefs.edit().putString(keyWaterHistory, Gson().toJson(map)).apply()
    }

    private fun buildWeekSeriesSundayToSaturday(): Pair<List<String>, List<Int>> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val type = object : TypeToken<Map<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val stored: Map<String, Int> = if (json.isNullOrEmpty()) {
            emptyMap()
        } else {
            try {
                Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap()
            } catch (_: Exception) {
                emptyMap()
            }
        }

        val cal = java.util.Calendar.getInstance()
        // Move to Sunday of the current week
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }

        val sdfKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val sdfDay = SimpleDateFormat("EEE", Locale.getDefault())

        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()
        val todayKeyNow = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val prefsRoot = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        // Iterate Sunday -> Saturday
        for (i in 0 until 7) {
            val date = cal.time
            val key = sdfKey.format(date)
            val dayLabel = sdfDay.format(date)
            labels.add(dayLabel)
            val baseVal = stored[key] ?: 0
            // If this is today, override with latest ml-based value to avoid stale/capped history
            val finalVal = if (key == todayKeyNow) {
                val storedDayMl = prefsRoot.getString("water_ml_day", null)
                if (storedDayMl == todayKeyNow) (prefsRoot.getInt("water_ml", 0) / 500).coerceAtLeast(0) else baseVal
            } else baseVal
            values.add(finalVal)
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return labels to values
    }

    // Weekly series in milliliters for precise rendering (supports 250ml, 750ml, etc.)
    private fun buildWeekSeriesSundayToSaturdayMl(): Pair<List<String>, List<Int>> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val type = object : TypeToken<Map<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val storedCups: Map<String, Int> = if (json.isNullOrEmpty()) {
            emptyMap()
        } else {
            try { Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap() } catch (_: Exception) { emptyMap() }
        }

        val cal = java.util.Calendar.getInstance()
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }

        val sdfKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val sdfDay = SimpleDateFormat("EEE", Locale.getDefault())
        val labels = mutableListOf<String>()
        val valuesMl = mutableListOf<Int>()
        val todayKeyNow = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val prefsRoot = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)

        for (i in 0 until 7) {
            val date = cal.time
            val key = sdfKey.format(date)
            labels.add(sdfDay.format(date))
            // Start with history in cups and convert to ml
            var ml = (storedCups[key] ?: 0) * cupMl
            // If today, use exact ml from water_ml (not quantized to cups)
            if (key == todayKeyNow) {
                val storedDayMl = prefsRoot.getString("water_ml_day", null)
                if (storedDayMl == todayKeyNow) ml = prefsRoot.getInt("water_ml", 0).coerceAtLeast(0)
            }
            valuesMl.add(ml)
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return labels to valuesMl
    }

    private fun buildCalendarYearSeries(): Pair<List<String>, List<Int>> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val type = object : TypeToken<Map<String, Int>>() {}.type
        val json = prefs.getString(keyWaterHistory, null)
        val stored: Map<String, Int> = if (json.isNullOrEmpty()) emptyMap() else try {
            Gson().fromJson<Map<String, Int>>(json, type) ?: emptyMap()
        } catch (_: Exception) { emptyMap() }

        // Start at Jan 1st of the current year
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.MONTH, java.util.Calendar.JANUARY)
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        val targetYear = cal.get(java.util.Calendar.YEAR)

        val sdfKey = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        val sdfMonthLabel = SimpleDateFormat("MMM", Locale.getDefault())

        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()

        for (m in 0 until 12) {
            val monthStart = cal.clone() as java.util.Calendar
            val monthLabel = sdfMonthLabel.format(monthStart.time)

            // iterate through days of this month
            var totalCups = 0
            var dayCount = 0
            while ((cal.get(java.util.Calendar.MONTH) == monthStart.get(java.util.Calendar.MONTH)) &&
                (cal.get(java.util.Calendar.YEAR) == targetYear)) {
                val key = sdfKey.format(cal.time)
                val cups = stored[key] ?: 0
                totalCups += cups
                dayCount += 1
                cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            }

            // Use TOTAL cups for the month (not average) to be visible on large monthly scale
            labels.add(monthLabel)
            values.add(totalCups)
        }

        return labels to values
    }

    private fun loadAllHabits(): List<Habit> {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val json = prefs.getString(keyHabits, null) ?: return emptyList()
        val type = object : TypeToken<List<Habit>>() {}.type
        return try {
            Gson().fromJson<List<Habit>>(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveHabits(list: List<Habit>) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit().putString(keyHabits, Gson().toJson(list)).apply()
    }

    private fun filterForToday(habits: List<Habit>): List<Habit> {
        val cal = Calendar.getInstance(TimeZone.getDefault())
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun..7=Sat
        val todayIdx = (dayOfWeek - 1) % 7 // 0=Sun..6=Sat
        return habits.filter { h ->
            // If repeatDays empty, consider it valid every day; otherwise must contain today
            h.repeatDays.isEmpty() || h.repeatDays.contains(todayIdx)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun ensureActivityRecognitionPermissionAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                requireContext(),
                android.Manifest.permission.ACTIVITY_RECOGNITION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestActivityRecPermission.launch(android.Manifest.permission.ACTIVITY_RECOGNITION)
                return
            }
        }
        startStepCounter()
    }

    private fun startStepCounter() {
        val mgr = stepCounterManager ?: return
        if (mgr.isAvailable) {
            mgr.start()
        } else {
            // Optionally show a dialog/toast that the device lacks a step counter sensor
        }
    }

    override fun onPause() {
        super.onPause()
        stepCounterManager?.stop()
    }

    // --- Steps goal helpers ---
    private fun getStepsGoal(): Int {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        return prefs.getInt(keyStepsGoal, defaultStepsGoal)
    }

    private fun setStepsGoal(goal: Int) {
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit().putInt(keyStepsGoal, goal).apply()
    }

    // Reset today's steps to 0 at the start of a new day so the small card and charts start fresh
    private fun resetStepsIfNewDay() {
        val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val sdf = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault())
        val todayKey = sdf.format(java.util.Date())
        val lastDay = prefs.getString("steps_last_day", null)
        if (lastDay != todayKey) {
            prefs.edit()
                .putString("steps_last_day", todayKey)
                .putInt("steps_" + todayKey, 0)
                .putInt("steps_baseline_" + todayKey, -1) // unset baseline for today
                .apply()
            // Ensure the small steps card shows 0 immediately
            updateSteps(0)
        } else {
            // Same day: if today's per-day entry is missing, create it with 0 and show 0
            val hasToday = prefs.contains("steps_" + todayKey)
            if (!hasToday) {
                prefs.edit()
                    .putInt("steps_" + todayKey, 0)
                    .putInt("steps_baseline_" + todayKey, -1)
                    .apply()
                updateSteps(0)
            }
        }
    }

    

    private fun buildWeeklyStepsSeries(): Quadruple<List<String>, List<Int>, Int, Int> {
        val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val cal = java.util.Calendar.getInstance()
        cal.firstDayOfWeek = java.util.Calendar.SUNDAY
        while (cal.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.SUNDAY) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        val sdfKeyRepo = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault())
        val sdfDay = SimpleDateFormat("EEE", Locale.getDefault())
        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()
        var maxVal = 0
        for (i in 0 until 7) {
            val date = cal.time
            labels.add(sdfDay.format(date))
            val key = "steps_" + sdfKeyRepo.format(date)
            val v = prefs.getInt(key, 0)
            values.add(v)
            if (v > maxVal) maxVal = v
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        val yMax = ((maxVal + 999) / 1000) * 1000 + 1000 // round up to next 1000 + headroom
        val yStep = maxOf(1000, yMax / 5)
        return Quadruple(labels, values, yMax, yStep)
    }

    private fun buildMonthlyStepsSeries(): Quadruple<List<String>, List<Int>, Int, Int> {
        val prefs = requireContext().getSharedPreferences("HealthAppPrefs", Context.MODE_PRIVATE)
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.MONTH, java.util.Calendar.JANUARY)
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        val targetYear = cal.get(java.util.Calendar.YEAR)
        val sdfKeyRepo = java.text.SimpleDateFormat("yyyy_M_d", java.util.Locale.getDefault())
        val sdfMonth = SimpleDateFormat("MMM", Locale.getDefault())
        val labels = mutableListOf<String>()
        val values = mutableListOf<Int>()
        var maxVal = 0
        for (m in 0 until 12) {
            val monthStart = cal.clone() as java.util.Calendar
            labels.add(sdfMonth.format(monthStart.time))
            var monthTotal = 0
            while (cal.get(java.util.Calendar.MONTH) == monthStart.get(java.util.Calendar.MONTH) &&
                cal.get(java.util.Calendar.YEAR) == targetYear) {
                val key = "steps_" + sdfKeyRepo.format(cal.time)
                monthTotal += prefs.getInt(key, 0)
                cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            values.add(monthTotal)
            if (monthTotal > maxVal) maxVal = monthTotal
        }
        val yMax = ((maxVal + 9999) / 10000) * 10000 + 10000 // round to next 10k + headroom
        val yStep = maxOf(2000, yMax / 5)
        return Quadruple(labels, values, yMax, yStep)
    }

    // Simple data holder since Kotlin Triple is only 3 values
    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}

