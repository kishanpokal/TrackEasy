package com.kishan.trackeasy

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.kishan.trackeasy.viewmodel.SplashState
import com.kishan.trackeasy.viewmodel.SplashViewModel
import com.kishan.trackeasy.viewmodel.SplashViewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SplashActivity : AppCompatActivity() {

    private val viewModel: SplashViewModel by viewModels {
        SplashViewModelFactory(
            application,
            com.google.firebase.auth.FirebaseAuth.getInstance(),
            com.google.firebase.firestore.FirebaseFirestore.getInstance(),
            com.kishan.trackeasy.data.DataStoreManager(this)
        )
    }

    private var noInternetDialog: AlertDialog? = null  // New: Track dialog for dismiss

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val logo = findViewById<ImageView>(R.id.logoImage)
        val appName = findViewById<TextView>(R.id.appName)
        val appSlogan = findViewById<TextView>(R.id.appSlogan)

        // Initial state
        logo.alpha = 0f
        logo.scaleX = 0.8f
        logo.scaleY = 0.8f
        appName.alpha = 0f
        appSlogan.alpha = 0f

        splashScreen.setOnExitAnimationListener { splashViewProvider ->
            splashViewProvider.view.animate()
                .alpha(0f)
                .setDuration(300L)
                .withEndAction {
                    splashViewProvider.remove()
                    playCustomAnimation(logo, appName, appSlogan)
                }
                .start()
        }
    }

    private fun playCustomAnimation(logo: ImageView, appName: TextView, appSlogan: TextView) {
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900).start()
        appName.animate().alpha(1f).setDuration(1000).setStartDelay(300).start()
        appSlogan.animate().alpha(1f).setDuration(1000).setStartDelay(600)
            .withEndAction { observeViewModel() }
            .start()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            viewModel.state.collectLatest { state ->
                when (state) {
                    SplashState.NavigateLogin -> navigateAfterDelay(LoginActivity::class.java)
                    SplashState.NavigateOnboarding -> navigateAfterDelay(OnboardingActivity::class.java)
                    SplashState.NavigateNotifications -> requestNotificationPermission()
                    SplashState.NavigateHome -> navigateAfterDelay(MainActivity::class.java)
                    SplashState.NoInternet -> showNoInternetDialog()  // New: Handle offline
                    else -> Unit
                }
            }
        }
    }

    // New: Show dialog for no internet with retry
    private fun showNoInternetDialog() {
        if (noInternetDialog?.isShowing == true) {
            Log.d("SplashActivity", "Dialog already showing, skipping")
            return
        }
        noInternetDialog = AlertDialog.Builder(this)
            .setTitle("No Internet Connection")
            .setMessage("Please check your internet connection and try again.")
            .setPositiveButton("Retry") { _, _ ->
                // Dismiss first, then retry
                noInternetDialog?.dismiss()
                noInternetDialog = null
                // Optional: Brief delay for UX
                lifecycleScope.launch {
                    delay(500)  // Feels responsive, not instant-fail
                    viewModel.retryFlow()
                }
            }
            .setCancelable(false)
            .show()
        Log.d("SplashActivity", "NoInternet dialog shown")
    }

    private fun navigateAfterDelay(destination: Class<*>) {
        lifecycleScope.launch {
            delay(300)
            startActivity(Intent(this@SplashActivity, destination))
            finish()
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when {
                ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED -> {
                    viewModel.onNotificationPermissionResult(true)
                }
                else -> {
                    requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        } else {
            viewModel.onNotificationPermissionResult(true)
        }
    }

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onNotificationPermissionResult(granted)
            if (granted) {
                Toast.makeText(this, "Notifications enabled", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Notifications disabled", Toast.LENGTH_SHORT).show()
            }

            lifecycleScope.launch {
                delay(200)
                startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                finish()
            }
        }
}