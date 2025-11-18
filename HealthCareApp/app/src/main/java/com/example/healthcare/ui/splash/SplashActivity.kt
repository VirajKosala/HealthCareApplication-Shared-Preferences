package com.example.healthcare.ui.splash

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.example.healthcare.R
import com.example.healthcare.ui.auth.SignInActivity
import com.example.healthcare.MainActivity

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // Brief delay to show the splash, then navigate to the PIN screen (or main if no PIN)
        Handler(Looper.getMainLooper()).postDelayed({
            val authPrefs = getSharedPreferences("auth_prefs", MODE_PRIVATE)
            val email = authPrefs.getString("user_email", null)
            val password = authPrefs.getString("user_password", null)
            val staySignedIn = authPrefs.getBoolean("stay_signed_in", false)

            val next = if (email.isNullOrEmpty() || password.isNullOrEmpty() || !staySignedIn) {
                // Not signed in or chose not to stay signed in -> go to Sign In
                Intent(this, SignInActivity::class.java)
            } else {
                // Signed in -> go directly to the app
                Intent(this, MainActivity::class.java)
            }
            startActivity(next)
            finish()
        }, 900)
    }
}
