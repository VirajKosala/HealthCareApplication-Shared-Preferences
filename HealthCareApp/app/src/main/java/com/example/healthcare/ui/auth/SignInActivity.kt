package com.example.healthcare.ui.auth

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.Patterns
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.healthcare.R
import com.example.healthcare.MainActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputLayout

class SignInActivity : AppCompatActivity() {

    private val prefsName = "auth_prefs"
    private val keyEmail = "user_email"
    private val keyPassword = "user_password" // NOTE: demo only, not secure
    private val keyStaySignedIn = "stay_signed_in"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_in)

        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)

        val emailInput: EditText = findViewById(R.id.inputEmail)
        val passwordInput: EditText = findViewById(R.id.inputPassword)
        val tilEmail: TextInputLayout = findViewById(R.id.tilEmail)
        val tilPassword: TextInputLayout = findViewById(R.id.tilPassword)
        val keepLoggedIn: CheckBox = findViewById(R.id.checkboxKeepLoggedIn)
        val btnSignIn: MaterialButton = findViewById(R.id.btnSignIn)
        val linkSignUp: TextView = findViewById(R.id.linkSignUp)
        val linkForgot: TextView = findViewById(R.id.linkForgotPassword)
        val errorText: TextView = findViewById(R.id.textError)

        passwordInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

        // Prefill stay signed in
        keepLoggedIn.isChecked = prefs.getBoolean(keyStaySignedIn, false)

        fun clearErrors() {
            tilEmail.error = null
            tilPassword.error = null
            errorText.visibility = View.GONE
        }

        // Clear errors as user types
        emailInput.addTextChangedListener(object: TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { tilEmail.error = null }
            override fun afterTextChanged(s: Editable?) {}
        })
        passwordInput.addTextChangedListener(object: TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { tilPassword.error = null }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnSignIn.setOnClickListener {
            val email = emailInput.text?.toString()?.trim().orEmpty()
            val password = passwordInput.text?.toString()?.trim().orEmpty()

            val savedEmail = prefs.getString(keyEmail, null)
            val savedPassword = prefs.getString(keyPassword, null)

            clearErrors()
            var valid = true
            if (email.isEmpty()) { tilEmail.error = getString(R.string.error_fields_required); valid = false }
            else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { tilEmail.error = getString(R.string.invalid_email); valid = false }
            if (password.isEmpty()) { tilPassword.error = getString(R.string.error_fields_required); valid = false }
            if (!valid) return@setOnClickListener

            // If no account is registered yet, guide user to Sign Up
            if (savedEmail.isNullOrEmpty() || savedPassword.isNullOrEmpty()) {
                showError(errorText, "No account found. Please Sign Up first.")
                return@setOnClickListener
            }

            if (email.equals(savedEmail, ignoreCase = true) && password == savedPassword) {
                prefs.edit().putBoolean(keyStaySignedIn, keepLoggedIn.isChecked).apply()
                goToApp()
            } else {
                showError(errorText, getString(R.string.error_invalid_credentials))
            }
        }

        linkSignUp.setOnClickListener {
            startActivity(Intent(this, SignUpActivity::class.java))
        }

        linkForgot.setOnClickListener {
            showError(errorText, getString(R.string.not_implemented))
        }
    }

    private fun showError(target: TextView, msg: String) {
        target.visibility = View.VISIBLE
        target.text = msg
    }

    private fun goToApp() {
        startActivity(Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        finish()
    }
}
