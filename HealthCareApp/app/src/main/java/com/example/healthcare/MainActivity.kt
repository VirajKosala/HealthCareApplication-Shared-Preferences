package com.example.healthcare

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.findNavController
import androidx.navigation.ui.setupWithNavController
import com.example.healthcare.databinding.ActivityMainBinding
import com.google.android.material.bottomnavigation.BottomNavigationView
import dagger.hilt.android.AndroidEntryPoint
import com.example.healthcare.R
import androidx.navigation.NavOptions

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navView: BottomNavigationView = binding.bottomNavigation
        val navController = findNavController(R.id.nav_host_fragment)
        navView.setupWithNavController(navController)

        // Force bottom-nav selections to go to their root destinations and dismiss Notifications
        navView.setOnItemSelectedListener { item ->
            val options = NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setPopUpTo(R.id.nav_graph, false)
                .build()

            // If Notifications is currently displayed, remove it first
            if (navController.currentDestination?.id == R.id.navigation_notifications) {
                navController.popBackStack()
            }

            when (item.itemId) {
                R.id.navigation_home -> {
                    navController.navigate(R.id.navigation_home, null, options)
                    true
                }
                R.id.navigation_habits -> {
                    navController.navigate(R.id.navigation_habits, null, options)
                    true
                }
                R.id.navigation_steps -> {
                    navController.navigate(R.id.navigation_steps, null, options)
                    true
                }
                R.id.navigation_mood -> {
                    navController.navigate(R.id.navigation_mood, null, options)
                    true
                }
                R.id.navigation_profile -> {
                    navController.navigate(R.id.navigation_profile, null, options)
                    true
                }
                else -> false
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        val navController = findNavController(R.id.nav_host_fragment)
        return navController.navigateUp() || super.onSupportNavigateUp()
    }

    override fun onResume() {
        super.onResume()
        // If user re-enters app and Notifications is on top, redirect to Home automatically
        val navController = findNavController(R.id.nav_host_fragment)
        if (navController.currentDestination?.id == R.id.navigation_notifications) {
            navController.popBackStack(R.id.navigation_home, false)
            navController.navigate(R.id.navigation_home)
            // Sync bottom nav selection to Home
            binding.bottomNavigation.selectedItemId = R.id.navigation_home
        }
    }
}
