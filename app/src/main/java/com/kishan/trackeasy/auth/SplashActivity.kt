package com.kishan.trackeasy.auth
import com.kishan.trackeasy.R

import com.kishan.trackeasy.home.MainActivity
import com.kishan.trackeasy.onboarding.OnboardingActivity

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.BounceInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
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

    private var noInternetDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // Get all views
        val logo = findViewById<ImageView>(R.id.logoImage)
        val appName = findViewById<TextView>(R.id.appName)
        val appSlogan = findViewById<TextView>(R.id.appSlogan)
        val circleOuter = findViewById<View>(R.id.circleOuter)
        val circleMiddle = findViewById<View>(R.id.circleMiddle)
        val circleInner = findViewById<View>(R.id.circleInner)
        val underlineAccent = findViewById<View>(R.id.underlineAccent)
        val dot1 = findViewById<View>(R.id.dot1)
        val dot2 = findViewById<View>(R.id.dot2)
        val dot3 = findViewById<View>(R.id.dot3)
        val versionText = findViewById<TextView>(R.id.versionText)
        val poweredByText = findViewById<TextView>(R.id.poweredByText)

        // Set initial states
        setupInitialStates(
            logo, appName, appSlogan, circleOuter, circleMiddle, circleInner,
            underlineAccent, dot1, dot2, dot3, versionText, poweredByText
        )

        splashScreen.setOnExitAnimationListener { splashViewProvider ->
            splashViewProvider.view.animate()
                .alpha(0f)
                .setDuration(400L)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .withEndAction {
                    splashViewProvider.remove()
                }
                .start()

            lifecycleScope.launch {
                delay(100)
                playFullAnimation(
                    logo, appName, appSlogan, circleOuter, circleMiddle, circleInner,
                    underlineAccent, dot1, dot2, dot3, versionText, poweredByText
                )
            }
        }
    }

    private fun setupInitialStates(
        logo: ImageView, appName: TextView, appSlogan: TextView,
        circleOuter: View, circleMiddle: View, circleInner: View,
        underlineAccent: View, dot1: View, dot2: View, dot3: View,
        versionText: TextView, poweredByText: TextView
    ) {
        // Circles
        circleOuter.apply {
            alpha = 0f
            scaleX = 0.3f
            scaleY = 0.3f
        }
        circleMiddle.apply {
            alpha = 0f
            scaleX = 0.3f
            scaleY = 0.3f
        }
        circleInner.apply {
            alpha = 0f
            scaleX = 0.3f
            scaleY = 0.3f
        }

        // Logo
        logo.apply {
            alpha = 0f
            scaleX = 0.2f
            scaleY = 0.2f
            rotation = -360f
        }

        // Text
        appName.apply {
            alpha = 0f
            translationY = 80f
            scaleX = 0.8f
            scaleY = 0.8f
        }

        underlineAccent.apply {
            alpha = 0f
            scaleX = 0f
        }

        appSlogan.apply {
            alpha = 0f
            translationY = 50f
        }

        // Dots
        listOf(dot1, dot2, dot3).forEach {
            it.alpha = 0f
            it.scaleX = 0f
            it.scaleY = 0f
        }

        // Bottom text
        versionText.apply {
            alpha = 0f
            translationY = 30f
        }
        poweredByText.apply {
            alpha = 0f
            translationY = 30f
        }
    }

    private fun playFullAnimation(
        logo: ImageView, appName: TextView, appSlogan: TextView,
        circleOuter: View, circleMiddle: View, circleInner: View,
        underlineAccent: View, dot1: View, dot2: View, dot3: View,
        versionText: TextView, poweredByText: TextView
    ) {
        // 1. Animate circles (cascading effect)
        animateCircle(circleOuter, 0L, 1.1f)
        animateCircle(circleMiddle, 150L, 1.1f)
        animateCircle(circleInner, 300L, 1.1f)

        // 2. Animate logo (after circles start)
        logo.animate()
            .alpha(1f)
            .scaleX(1.2f)
            .scaleY(1.2f)
            .rotation(0f)
            .setStartDelay(400L)
            .setDuration(1000L)
            .setInterpolator(BounceInterpolator())
            .withEndAction {
                logo.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(300L)
                    .setInterpolator(AccelerateDecelerateInterpolator())
                    .withEndAction {
                        startContinuousPulse(logo, circleOuter, circleMiddle, circleInner)
                    }
                    .start()
            }
            .start()

        // 3. Animate app name
        appName.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(1100L)
            .setDuration(700L)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()

        // 4. Animate underline accent
        underlineAccent.animate()
            .alpha(1f)
            .scaleX(1f)
            .setStartDelay(1400L)
            .setDuration(500L)
            .setInterpolator(OvershootInterpolator(1.5f))
            .start()

        // 5. Animate slogan
        appSlogan.animate()
            .alpha(0.95f)
            .translationY(0f)
            .setStartDelay(1700L)
            .setDuration(600L)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()

        // 6. Animate dots (sequential)
        animateDot(dot1, 2000L)
        animateDot(dot2, 2150L)
        animateDot(dot3, 2300L)

        // 7. Animate bottom text
        versionText.animate()
            .alpha(0.5f)
            .translationY(0f)
            .setStartDelay(2400L)
            .setDuration(500L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        poweredByText.animate()
            .alpha(0.4f)
            .translationY(0f)
            .setStartDelay(2600L)
            .setDuration(500L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                observeViewModel()
            }
            .start()
    }

    private fun animateCircle(circle: View, delay: Long, targetScale: Float) {
        circle.animate()
            .alpha(1f)
            .scaleX(targetScale)
            .scaleY(targetScale)
            .setStartDelay(delay)
            .setDuration(800L)
            .setInterpolator(OvershootInterpolator(1.3f))
            .withEndAction {
                circle.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(400L)
                    .setInterpolator(AccelerateDecelerateInterpolator())
                    .start()
            }
            .start()
    }

    private fun animateDot(dot: View, delay: Long) {
        dot.animate()
            .alpha(0.8f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(delay)
            .setDuration(300L)
            .setInterpolator(OvershootInterpolator(2f))
            .start()
    }

    private fun startContinuousPulse(
        logo: ImageView,
        circleOuter: View,
        circleMiddle: View,
        circleInner: View
    ) {
        // Logo pulse
        val logoScaleX = ObjectAnimator.ofFloat(logo, "scaleX", 1f, 1.1f).apply {
            duration = 2500
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }

        val logoScaleY = ObjectAnimator.ofFloat(logo, "scaleY", 1f, 1.1f).apply {
            duration = 2500
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }

        // Circles pulse (slower, subtle)
        val outerPulse = ObjectAnimator.ofFloat(circleOuter, "scaleX", 1f, 1.03f).apply {
            duration = 3000
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }

        val outerPulseY = ObjectAnimator.ofFloat(circleOuter, "scaleY", 1f, 1.03f).apply {
            duration = 3000
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }

        AnimatorSet().apply {
            playTogether(logoScaleX, logoScaleY, outerPulse, outerPulseY)
            start()
        }
    }

    private fun navigateAfterDelay(destination: Class<*>) {
        val views = listOf(
            findViewById<ImageView>(R.id.logoImage),
            findViewById<TextView>(R.id.appName),
            findViewById<TextView>(R.id.appSlogan),
            findViewById<View>(R.id.circleOuter),
            findViewById<View>(R.id.circleMiddle),
            findViewById<View>(R.id.circleInner),
            findViewById<View>(R.id.underlineAccent),
            findViewById<View>(R.id.dot1),
            findViewById<View>(R.id.dot2),
            findViewById<View>(R.id.dot3),
            findViewById<TextView>(R.id.versionText),
            findViewById<TextView>(R.id.poweredByText)
        )

        val fadeOutDuration = 500L

        views.forEach { view ->
            view.animate()
                .alpha(0f)
                .setDuration(fadeOutDuration)
                .start()
        }

        lifecycleScope.launch {
            delay(fadeOutDuration + 100)
            startActivity(Intent(this@SplashActivity, destination))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            finish()
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            viewModel.state.collectLatest { state ->
                when (state) {
                    SplashState.NavigateLogin -> navigateAfterDelay(LoginActivity::class.java)
                    SplashState.NavigateOnboarding -> navigateAfterDelay(OnboardingActivity::class.java)
                    SplashState.NavigateNotifications -> requestNotificationPermission()
                    SplashState.NavigateHome -> navigateAfterDelay(MainActivity::class.java)
                    SplashState.NoInternet -> showNoInternetDialog()
                    else -> Unit
                }
            }
        }
    }

    private fun showNoInternetDialog() {
        if (noInternetDialog?.isShowing == true) {
            Log.d("SplashActivity", "Dialog already showing, skipping")
            return
        }
        noInternetDialog = AlertDialog.Builder(this)
            .setTitle("No Internet Connection")
            .setMessage("Please check your internet connection and try again.")
            .setPositiveButton("Retry") { _, _ ->
                noInternetDialog?.dismiss()
                noInternetDialog = null
                lifecycleScope.launch {
                    delay(500)
                    viewModel.retryFlow()
                }
            }
            .setCancelable(false)
            .show()
        Log.d("SplashActivity", "NoInternet dialog shown")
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