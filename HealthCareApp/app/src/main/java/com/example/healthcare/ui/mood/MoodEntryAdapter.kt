package com.example.healthcare.ui.mood

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.healthcare.R
import com.example.healthcare.data.model.Mood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.google.android.material.card.MaterialCardView
import androidx.core.content.ContextCompat

class MoodEntryAdapter(
    private val onDelete: (Mood) -> Unit
) : RecyclerView.Adapter<MoodEntryAdapter.VH>() {

    private val items = mutableListOf<Mood>()
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    fun submitList(list: List<Mood>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_mood_entry, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val card: MaterialCardView = itemView.findViewById(R.id.moodCard)
        private val time: TextView = itemView.findViewById(R.id.moodTime)
        private val emoji: TextView = itemView.findViewById(R.id.moodEmoji)
        private val note: TextView = itemView.findViewById(R.id.moodNote)
        private val btnDelete: android.widget.ImageButton? = itemView.findViewById(R.id.btnDelete)
        fun bind(m: Mood) {
            time.text = timeFmt.format(Date(m.timestamp))
            emoji.text = " ${emojiFor(m.mood)}"
            val n = m.note.trim()
            if (n.isEmpty()) {
                note.text = ""
                note.visibility = View.GONE
            } else {
                note.visibility = View.VISIBLE
                note.text = n
            }

            // Apply per-mood background tint to the card
            val colorRes = colorFor(m.mood)
            val color = ContextCompat.getColor(itemView.context, colorRes)
            card.setCardBackgroundColor(color)
            btnDelete?.setOnClickListener { onDelete(m) }
        }
    }
}

private fun emojiFor(mood: String): String {
    val up = mood.uppercase(Locale.getDefault())
    if (up.startsWith("OTHER:")) {
        // extract the part after OTHER:
        val idx = mood.indexOf(":")
        if (idx >= 0 && idx + 1 < mood.length) {
            return mood.substring(idx + 1)
        }
    }
    return when (up) {
        "HAPPY" -> "😊"
        "NEUTRAL" -> "😐"
        "SAD" -> "😞"
        "ANGRY" -> "😠"
        "TIRED" -> "😴"
        else -> "🙂"
    }
}

private fun colorFor(mood: String): Int {
    val up = mood.uppercase(Locale.getDefault())
    return when {
        up.startsWith("OTHER:") -> R.color.mood_other_bg
        up == "HAPPY" -> R.color.mood_happy_bg
        up == "NEUTRAL" -> R.color.mood_neutral_bg
        up == "SAD" -> R.color.mood_sad_bg
        up == "ANGRY" -> R.color.mood_angry_bg
        up == "TIRED" -> R.color.mood_tired_bg
        else -> R.color.mood_neutral_bg
    }
}

