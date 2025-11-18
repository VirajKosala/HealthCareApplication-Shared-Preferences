package com.example.healthcare.ui.security

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.healthcare.MainActivity
import com.example.healthcare.R

class PinLockActivity : AppCompatActivity() {

    private val prefsName = "ayubo_prefs"
    private val keyPin = "profile_pin"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pin_lock)

        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val savedPin = prefs.getString(keyPin, null)

        val title: TextView = findViewById(R.id.lockTitle)
        val message: TextView = findViewById(R.id.lockMessage)
        val input: EditText = findViewById(R.id.pinInput)
        val confirmInput: EditText? = findViewById(R.id.pinConfirmInput)
        val confirmLayout: View? = findViewById(R.id.pinConfirmLayout)
        val submit: Button = findViewById(R.id.pinSubmit)
        val error: TextView = findViewById(R.id.pinError)

        // Configure input: numeric password, 4-6 digits
        input.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.filters = arrayOf(InputFilter.LengthFilter(6))
        input.imeOptions = EditorInfo.IME_ACTION_DONE
        confirmInput?.apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(6))
            imeOptions = EditorInfo.IME_ACTION_DONE
        }

        if (savedPin.isNullOrEmpty()) {
            // Setup Mode: Show confirm field and save new PIN
            title.text = "Set PIN"
            message.text = "Enter and confirm a new PIN"
            submit.text = "Save PIN"
            confirmLayout?.visibility = View.VISIBLE

            submit.setOnClickListener {
                val p1 = input.text?.toString()?.trim().orEmpty()
                val p2 = confirmInput?.text?.toString()?.trim().orEmpty()

                when {
                    p1.length < 4 -> {
                        error.visibility = View.VISIBLE
                        error.text = "PIN must be at least 4 digits"
                        return@setOnClickListener
                    }
                    p1 != p2 -> {
                        error.visibility = View.VISIBLE
                        error.text = "PINs do not match"
                        return@setOnClickListener
                    }
                    else -> {
                        prefs.edit().putString(keyPin, p1).apply()
                        goToMain()
                    }
                }
            }
        } else {
            // Unlock Mode: Validate PIN and continue
            confirmLayout?.visibility = View.GONE

            submit.setOnClickListener {
                val entered = input.text?.toString()?.trim().orEmpty()
                if (entered == savedPin) {
                    goToMain()
                } else {
                    error.visibility = View.VISIBLE
                    error.text = getString(R.string.incorrect_pin)
                    input.text?.clear()
                    input.requestFocus()
                }
            }
        }

        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit.performClick(); true
            } else false
        }
    }

    private fun goToMain() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finish()
    }
}

