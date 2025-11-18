package com.example.healthcare.ui.auth

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.Patterns
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.healthcare.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputLayout

class SignUpActivity : AppCompatActivity() {

    private val prefsName = "auth_prefs"
    private val keyEmail = "user_email"
    private val keyPassword = "user_password" // demo only; not secure

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up)

        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)

        val inputEmail: EditText = findViewById(R.id.inputEmail)
        val inputPassword: EditText = findViewById(R.id.inputPassword)
        val inputConfirm: EditText = findViewById(R.id.inputConfirmPassword)
        val tilEmail: TextInputLayout = findViewById(R.id.tilEmail)
        val tilPassword: TextInputLayout = findViewById(R.id.tilPassword)
        val tilConfirm: TextInputLayout = findViewById(R.id.tilConfirm)
        val btnCreate: MaterialButton = findViewById(R.id.btnCreateAccount)
        val linkSignIn: TextView = findViewById(R.id.linkSignIn)
        val errorText: TextView = findViewById(R.id.textError)

        inputPassword.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        inputConfirm.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

        fun clearErrors() {
            tilEmail.error = null
            tilPassword.error = null
            tilConfirm.error = null
            errorText.visibility = View.GONE
        }

        // Clear errors while typing
        listOf(
            inputEmail to tilEmail,
            inputPassword to tilPassword,
            inputConfirm to tilConfirm
        ).forEach { pair ->
            pair.first.addTextChangedListener(object: TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { pair.second.error = null }
                override fun afterTextChanged(s: Editable?) {}
            })
        }

        btnCreate.setOnClickListener {
            val email = inputEmail.text?.toString()?.trim().orEmpty()
            val password = inputPassword.text?.toString()?.trim().orEmpty()
            val confirm = inputConfirm.text?.toString()?.trim().orEmpty()

            clearErrors()
            var valid = true
            if (email.isEmpty()) { tilEmail.error = getString(R.string.error_fields_required); valid = false }
            else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { tilEmail.error = getString(R.string.invalid_email); valid = false }
            // Password strength: at least 6 chars, 1 digit, 1 letter
            val strong = password.length >= 6 && password.any { it.isDigit() } && password.any { it.isLetter() }
            if (!strong) { tilPassword.error = getString(R.string.error_password_policy); valid = false }
            if (confirm.isEmpty()) { tilConfirm.error = getString(R.string.error_fields_required); valid = false }
            else if (password != confirm) { tilConfirm.error = getString(R.string.error_password_mismatch); valid = false }

            if (!valid) return@setOnClickListener

            prefs.edit().putString(keyEmail, email)
                .putString(keyPassword, password)
                .apply()
            // Go back to sign in
            startActivity(Intent(this, SignInActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            })
            finish()
        }

        linkSignIn.setOnClickListener {
            finish()
        }
    }

    private fun showError(target: TextView, msg: String) {
        target.visibility = View.VISIBLE
        target.text = msg
    }
}
