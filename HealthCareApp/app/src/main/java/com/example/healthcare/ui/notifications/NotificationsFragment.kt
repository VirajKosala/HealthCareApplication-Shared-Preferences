package com.example.healthcare.ui.notifications

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import com.example.healthcare.R
import com.example.healthcare.ui.base.BaseFragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotificationsFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_notifications
    override val titleRes: Int = R.string.notifications

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val recycler: RecyclerView = view.findViewById(R.id.notificationsRecycler)
        val empty: TextView = view.findViewById(R.id.notificationsEmpty)
        view.findViewById<View>(R.id.notificationsBackButton)?.setOnClickListener {
            findNavController().navigateUp()
        }

        recycler.layoutManager = LinearLayoutManager(requireContext())
        val adapter = NotificationsAdapter(emptyList(), { item ->
            // Persist read state
            val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
            val readSet = prefs.getStringSet("notif_read_set", emptySet())?.toMutableSet() ?: mutableSetOf()
            readSet += item.id
            prefs.edit().putStringSet("notif_read_set", readSet).apply()
            // Update UI
            recycler.post {
                (recycler.adapter as? NotificationsAdapter)?.updateItemRead(item.id, true)
            }
        }, { item ->
            // Ask for confirmation before deleting
            com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete notification?")
                .setMessage("Are you sure you want to delete this notification?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete") { _, _ ->
                    // Delete from log and read set
                    val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
                    val csv = prefs.getString("notif_log", null) ?: return@setPositiveButton
                    val sep = "\u0001"
                    val updated = csv.split(sep).filter { it.isNotBlank() && it != item.id }.joinToString(sep)
                    val readSet = prefs.getStringSet("notif_read_set", emptySet())?.toMutableSet() ?: mutableSetOf()
                    readSet.remove(item.id)
                    prefs.edit().putString("notif_log", updated).putStringSet("notif_read_set", readSet).apply()

                    // Refresh adapter and empty state
                    val newItems = readLog(requireContext())
                    empty.isVisible = newItems.isEmpty()
                    (recycler.adapter as? NotificationsAdapter)?.submit(newItems.reversed())
                }
                .show()
        })
        recycler.adapter = adapter

        val items = readLog(requireContext())
        if (items.isEmpty()) {
            empty.isVisible = true
        } else {
            empty.isVisible = false
            adapter.submit(items.reversed())
        }
        // Clear badge count when visiting
        val prefs = requireContext().getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("notif_count", 0).apply()
    }

    override fun onStop() {
        super.onStop()
        // When user navigates to any other bottom-tab or screen, remove Notifications
        // so returning to the app shows the current tab content (e.g., Home), not this screen.
        if (isAdded && !requireActivity().isChangingConfigurations) {
            runCatching { findNavController().popBackStack() }
        }
    }

    private fun readLog(context: Context): List<NotificationItem> {
        val prefs = context.getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val csv = prefs.getString("notif_log", null) ?: return emptyList()
        val readSet = prefs.getStringSet("notif_read_set", emptySet()) ?: emptySet()
        val items = csv
            .split("\u0001")
            .filter { it.isNotBlank() }
            .map { line ->
                // Basic parsing: use prefixes to format nicer later if needed
                val title: String
                val message: String
                val meta: String = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date())
                if (line.startsWith("Hydration reminders set")) {
                    title = "Hydration reminders set"
                    message = line.substringAfter("— ", "")
                } else if (line.startsWith("Time to drink water")) {
                    title = "Time to drink water"
                    message = line.substringAfter("— ", "")
                } else {
                    title = "Notification"
                    message = line
                }
                NotificationItem(
                    id = line,
                    title = title,
                    message = message,
                    meta = meta,
                    isRead = readSet.contains(line)
                )
            }
        // Deduplicate by content (title + message) to avoid double entries with different IDs
        return items.distinctBy { it.title.trim() + "|" + it.message.trim() }
    }
}

