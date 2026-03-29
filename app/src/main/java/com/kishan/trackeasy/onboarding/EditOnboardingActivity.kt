package com.kishan.trackeasy.onboarding
import com.kishan.trackeasy.home.UserData
import com.kishan.trackeasy.R

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kishan.trackeasy.data.DataStoreManager
import com.kishan.trackeasy.models.Country
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private fun loadCountriesFromAssets(context: Context): List<Country> {
        return try {
                val json =
                        context.assets.open("countries.json").bufferedReader().use { it.readText() }
                val type = object : TypeToken<List<Country>>() {}.type
                Gson().fromJson(json, type)
        } catch (e: Exception) {
                android.util.Log.e(
                        "EditOnboardingActivity",
                        "Error loading countries from assets",
                        e
                )
                emptyList()
        }
}

class EditOnboardingActivity : ComponentActivity() {
        private lateinit var auth: FirebaseAuth
        private lateinit var firestore: FirebaseFirestore
        private val themeViewModel: ThemeViewModel by viewModels()

        override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)
                auth = FirebaseAuth.getInstance()
                firestore = FirebaseFirestore.getInstance()
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.navigationBarColor = android.graphics.Color.BLACK
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                val insetsController = WindowInsetsControllerCompat(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false

                @Suppress("DEPRECATION")
                val userData =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getSerializableExtra("EXTRA_USER_DATA", UserData::class.java)
                        } else {
                                intent.getSerializableExtra("EXTRA_USER_DATA") as? UserData
                        }

                if (userData == null) {
                        Toast.makeText(this, "Failed to load user data", Toast.LENGTH_SHORT).show()
                        finish()
                        return
                }

                setContent {
                        val themeMode by themeViewModel.themeMode.collectAsState()
                        TrackEasyTheme(themeMode = themeMode, dynamicColor = false) {
                                val scope = rememberCoroutineScope()
                                EditProfileScreen(
                                        userData = userData,
                                        auth = auth,
                                        firestore = firestore,
                                        themeViewModel = themeViewModel,
                                        onComplete = { finish() },
                                        coroutineScope = scope
                                )
                        }
                }
        }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun EditProfileScreen(
        userData: UserData,
        auth: FirebaseAuth,
        firestore: FirebaseFirestore,
        themeViewModel: ThemeViewModel,
        onComplete: () -> Unit,
        coroutineScope: CoroutineScope
) {
        var step by remember { mutableIntStateOf(1) }
        var isSaved by remember { mutableStateOf(false) }
        val focusManager = LocalFocusManager.current
        val colorScheme = MaterialTheme.colorScheme
        val context = LocalContext.current

        // Data states
        val countries = remember { loadCountriesFromAssets(context) }
        var selectedCountry by remember {
                mutableStateOf(
                        countries.find { it.name == userData.country } ?: countries.firstOrNull()
                )
        }
        var phone by remember { mutableStateOf(userData.phone.split(" ").getOrNull(1) ?: "") }
        var salaryDay by remember { mutableIntStateOf(userData.salaryDay) }

        val incomeList = remember {
                val list = mutableStateListOf<IncomeEntry2>()
                var id = 0
                userData.salary.forEach { (src, amt) -> list.add(IncomeEntry2(id++, src, amt)) }
                if (list.isEmpty()) list.add(IncomeEntry2(id, "Job", ""))
                list
        }

        val sourceOptions = listOf("Job", "Freelancing", "Business", "Investment", "Other")
        var walletName by remember { mutableStateOf(userData.walletName) }
        var walletColor by remember {
                mutableStateOf(
                        try {
                                Color(userData.walletColor.toColorInt())
                        } catch (_: Exception) {
                                colorScheme.primary
                        }
                )
        }
        var startingBalance by remember { mutableStateOf(userData.startingBalance) }
        val systemDark = isSystemInDarkTheme()
        var selectedThemeMode by remember {
                mutableStateOf(
                        when (userData.theme.lowercase()) {
                                "dark" -> ThemeMode.DARK
                                "light" -> ThemeMode.LIGHT
                                "amoled" -> ThemeMode.AMOLED
                                else -> if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
                        }
                )
        }
        var nickname by remember { mutableStateOf(userData.nickname) }
        val tagline = "Every Expense Under Control"
        val totalSalary = incomeList.sumOf { it.amount.toIntOrNull() ?: 0 }

        // Animation states
        val stepProgress =
                animateFloatAsState(
                        targetValue = step / 4f,
                        animationSpec =
                                spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = 300f
                                ),
                        label = "stepProgress"
                )

        Box(
                modifier =
                        Modifier.fillMaxSize()
                                .background(
                                        Brush.verticalGradient(
                                                listOf(
                                                        colorScheme.background,
                                                        colorScheme.surface.copy(alpha = 0.3f),
                                                        colorScheme.background
                                                )
                                        )
                                )
        ) {
                // Animated background decorations
                AnimatedBackgroundDecoration(colorScheme, step)

                LazyColumn(
                        modifier =
                                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                        item {
                                Spacer(Modifier.height(20.dp))

                                AnimatedContent(
                                        targetState = isSaved,
                                        transitionSpec = {
                                                fadeIn(tween(800, easing = EaseInOutCubic)) +
                                                        scaleIn(
                                                                initialScale = 0.8f,
                                                                animationSpec =
                                                                        tween(
                                                                                800,
                                                                                easing = EaseOutBack
                                                                        )
                                                        ) togetherWith
                                                        fadeOut(tween(400)) +
                                                                scaleOut(
                                                                        targetScale = 0.92f,
                                                                        animationSpec = tween(400)
                                                                )
                                        },
                                        label = "SavedState"
                                ) { saved ->
                                        if (saved) {
                                                SuccessAnimation(colorScheme, onComplete)
                                        } else {
                                                Card(
                                                        modifier =
                                                                Modifier.fillMaxWidth()
                                                                        .widthIn(max = 640.dp),
                                                        shape = RoundedCornerShape(32.dp),
                                                        colors =
                                                                CardDefaults.cardColors(
                                                                        containerColor =
                                                                                colorScheme.surface
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.95f
                                                                                        )
                                                                ),
                                                        elevation =
                                                                CardDefaults.cardElevation(
                                                                        defaultElevation = 16.dp,
                                                                        pressedElevation = 12.dp
                                                                )
                                                ) {
                                                        Column(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalAlignment =
                                                                        Alignment.CenterHorizontally
                                                        ) {
                                                                // Premium Logo Header
                                                                OnboardingLogoHeader(
                                                                        colorScheme,
                                                                        step,
                                                                        isEditMode = true
                                                                )

                                                                // Numbered Step Indicator
                                                                StepIndicatorRow(
                                                                        currentStep = step,
                                                                        totalSteps = 4,
                                                                        colorScheme = colorScheme
                                                                )

                                                                // Main Content with slide animation
                                                                AnimatedContent(
                                                                        targetState = step,
                                                                        transitionSpec = {
                                                                                if (targetState >
                                                                                                initialState
                                                                                ) {
                                                                                        slideInHorizontally(
                                                                                                initialOffsetX = {
                                                                                                        it
                                                                                                },
                                                                                                animationSpec =
                                                                                                        spring(
                                                                                                                dampingRatio =
                                                                                                                        Spring.DampingRatioMediumBouncy
                                                                                                        )
                                                                                        ) +
                                                                                                fadeIn() togetherWith
                                                                                                slideOutHorizontally(
                                                                                                        targetOffsetX = {
                                                                                                                -it /
                                                                                                                        2
                                                                                                        },
                                                                                                        animationSpec =
                                                                                                                tween(
                                                                                                                        300
                                                                                                                )
                                                                                                ) +
                                                                                                        fadeOut()
                                                                                } else {
                                                                                        slideInHorizontally(
                                                                                                initialOffsetX = {
                                                                                                        -it
                                                                                                },
                                                                                                animationSpec =
                                                                                                        spring(
                                                                                                                dampingRatio =
                                                                                                                        Spring.DampingRatioMediumBouncy
                                                                                                        )
                                                                                        ) +
                                                                                                fadeIn() togetherWith
                                                                                                slideOutHorizontally(
                                                                                                        targetOffsetX = {
                                                                                                                it /
                                                                                                                        2
                                                                                                        },
                                                                                                        animationSpec =
                                                                                                                tween(
                                                                                                                        300
                                                                                                                )
                                                                                                ) +
                                                                                                        fadeOut()
                                                                                }
                                                                        },
                                                                        label = "StepContent"
                                                                ) { currentStep ->
                                                                        Column(
                                                                                modifier =
                                                                                        Modifier.fillMaxWidth()
                                                                                                .padding(
                                                                                                        horizontal =
                                                                                                                28.dp,
                                                                                                        vertical =
                                                                                                                24.dp
                                                                                                )
                                                                        ) {
                                                                                when (currentStep) {
                                                                                        1 ->
                                                                                                Step1Content(
                                                                                                        countries,
                                                                                                        selectedCountry,
                                                                                                        phone,
                                                                                                        salaryDay,
                                                                                                        incomeList,
                                                                                                        sourceOptions,
                                                                                                        totalSalary,
                                                                                                        colorScheme,
                                                                                                        onCountryChange = {
                                                                                                                selectedCountry =
                                                                                                                        it
                                                                                                                phone =
                                                                                                                        ""
                                                                                                        },
                                                                                                        onPhoneChange = {
                                                                                                                val limit =
                                                                                                                        selectedCountry
                                                                                                                                ?.phoneLength
                                                                                                                                ?: 15
                                                                                                                if (it
                                                                                                                                .all {
                                                                                                                                        ch
                                                                                                                                        ->
                                                                                                                                        ch.isDigit()
                                                                                                                                } &&
                                                                                                                                it.length <=
                                                                                                                                        limit
                                                                                                                )
                                                                                                                        phone =
                                                                                                                                it
                                                                                                        },
                                                                                                        onSalaryDayChange = {
                                                                                                                salaryDay =
                                                                                                                        it
                                                                                                        },
                                                                                                        onNext = {
                                                                                                                if (selectedCountry ==
                                                                                                                                null ||
                                                                                                                                phone.isBlank() ||
                                                                                                                                totalSalary <=
                                                                                                                                        0
                                                                                                                ) {
                                                                                                                        Toast.makeText(
                                                                                                                                        context,
                                                                                                                                        "Complete all fields with valid income",
                                                                                                                                        Toast.LENGTH_SHORT
                                                                                                                                )
                                                                                                                                .show()
                                                                                                                } else {
                                                                                                                        step =
                                                                                                                                2
                                                                                                                }
                                                                                                        },
                                                                                                        focusManager
                                                                                                )
                                                                                        2 ->
                                                                                                Step2Content(
                                                                                                        walletName,
                                                                                                        walletColor,
                                                                                                        startingBalance,
                                                                                                        selectedCountry,
                                                                                                        totalSalary,
                                                                                                        colorScheme,
                                                                                                        onWalletNameChange = {
                                                                                                                if (it.length <=
                                                                                                                                20
                                                                                                                )
                                                                                                                        walletName =
                                                                                                                                it
                                                                                                        },
                                                                                                        onColorChange = {
                                                                                                                walletColor =
                                                                                                                        it
                                                                                                        },
                                                                                                        onBalanceChange = {
                                                                                                                if (it.all(
                                                                                                                                Char::isDigit
                                                                                                                        )
                                                                                                                )
                                                                                                                        startingBalance =
                                                                                                                                it
                                                                                                        },
                                                                                                        onBack = {
                                                                                                                step =
                                                                                                                        1
                                                                                                        },
                                                                                                        onNext = {
                                                                                                                val bal =
                                                                                                                        startingBalance
                                                                                                                                .toIntOrNull()
                                                                                                                                ?: 0
                                                                                                                if (walletName
                                                                                                                                .isBlank() ||
                                                                                                                                startingBalance
                                                                                                                                        .isBlank()
                                                                                                                ) {
                                                                                                                        Toast.makeText(
                                                                                                                                        context,
                                                                                                                                        "Fill all fields",
                                                                                                                                        Toast.LENGTH_SHORT
                                                                                                                                )
                                                                                                                                .show()
                                                                                                                } else if (bal >
                                                                                                                                totalSalary
                                                                                                                ) {
                                                                                                                        Toast.makeText(
                                                                                                                                        context,
                                                                                                                                        "Balance cannot exceed total income",
                                                                                                                                        Toast.LENGTH_SHORT
                                                                                                                                )
                                                                                                                                .show()
                                                                                                                } else
                                                                                                                        step =
                                                                                                                                3
                                                                                                        },
                                                                                                        focusManager
                                                                                                )
                                                                                        3 ->
                                                                                                Step3Content(
                                                                                                        selectedThemeMode,
                                                                                                        colorScheme,
                                                                                                        themeViewModel,
                                                                                                        onThemeChange = {
                                                                                                                selectedThemeMode =
                                                                                                                        it
                                                                                                                themeViewModel
                                                                                                                        .setTheme(
                                                                                                                                it
                                                                                                                        )
                                                                                                        },
                                                                                                        onBack = {
                                                                                                                step =
                                                                                                                        2
                                                                                                        },
                                                                                                        onNext = {
                                                                                                                step =
                                                                                                                        4
                                                                                                        }
                                                                                                )
                                                                                        4 ->
                                                                                                Step4Content(
                                                                                                        nickname,
                                                                                                        selectedCountry,
                                                                                                        walletName,
                                                                                                        walletColor,
                                                                                                        selectedThemeMode,
                                                                                                        salaryDay,
                                                                                                        tagline,
                                                                                                        colorScheme,
                                                                                                        onNicknameChange = {
                                                                                                                if (it.length <=
                                                                                                                                15
                                                                                                                )
                                                                                                                        nickname =
                                                                                                                                it
                                                                                                        },
                                                                                                        onBack = {
                                                                                                                step =
                                                                                                                        3
                                                                                                        },
                                                                                                        onSave = {
                                                                                                                saveUserData(
                                                                                                                        context,
                                                                                                                        auth,
                                                                                                                        firestore,
                                                                                                                        coroutineScope,
                                                                                                                        selectedCountry,
                                                                                                                        phone,
                                                                                                                        salaryDay,
                                                                                                                        incomeList,
                                                                                                                        walletName,
                                                                                                                        walletColor,
                                                                                                                        startingBalance,
                                                                                                                        selectedThemeMode,
                                                                                                                        nickname,
                                                                                                                        tagline,
                                                                                                                        onSuccess = {
                                                                                                                                isSaved =
                                                                                                                                        true
                                                                                                                        },
                                                                                                                        onError = {
                                                                                                                                msg
                                                                                                                                ->
                                                                                                                                Toast.makeText(
                                                                                                                                                context,
                                                                                                                                                msg,
                                                                                                                                                Toast.LENGTH_SHORT
                                                                                                                                        )
                                                                                                                                        .show()
                                                                                                                        }
                                                                                                                )
                                                                                                        },
                                                                                                        focusManager
                                                                                                )
                                                                                }
                                                                        }
                                                                }

                                                                Spacer(Modifier.height(8.dp))
                                                        }
                                                }
                                        }
                                }

                                Spacer(Modifier.height(40.dp))
                        }
                }
        }
}

// Part 2: Step Components and Animations

@Composable
private fun AnimatedBackgroundDecoration(colorScheme: ColorScheme, step: Int) {
        val infiniteTransition = rememberInfiniteTransition(label = "background")
        val offset1 by
                infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec =
                                infiniteRepeatable(
                                        tween(20000, easing = LinearEasing),
                                        RepeatMode.Restart
                                ),
                        label = "offset1"
                )
        val offset2 by
                infiniteTransition.animateFloat(
                        initialValue = 360f,
                        targetValue = 0f,
                        animationSpec =
                                infiniteRepeatable(
                                        tween(15000, easing = LinearEasing),
                                        RepeatMode.Restart
                                ),
                        label = "offset2"
                )

        Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize().alpha(0.15f)) {
                        val radius1 = size.minDimension * 0.4f
                        val radius2 = size.minDimension * 0.3f

                        drawCircle(
                                brush =
                                        Brush.radialGradient(
                                                listOf(
                                                        colorScheme.primary.copy(alpha = 0.3f),
                                                        Color.Transparent
                                                )
                                        ),
                                radius = radius1,
                                center =
                                        center.copy(
                                                x =
                                                        (center.x +
                                                                        kotlin.math.cos(
                                                                                offset1 *
                                                                                        kotlin.math
                                                                                                .PI /
                                                                                        180
                                                                        ) * 100)
                                                                .toFloat(),
                                                y =
                                                        (center.y +
                                                                        kotlin.math.sin(
                                                                                offset1 *
                                                                                        kotlin.math
                                                                                                .PI /
                                                                                        180
                                                                        ) * 100)
                                                                .toFloat()
                                        )
                        )

                        drawCircle(
                                brush =
                                        Brush.radialGradient(
                                                listOf(
                                                        colorScheme.tertiary.copy(alpha = 0.2f),
                                                        Color.Transparent
                                                )
                                        ),
                                radius = radius2,
                                center =
                                        center.copy(
                                                x =
                                                        (center.x -
                                                                        kotlin.math.cos(
                                                                                offset2 *
                                                                                        kotlin.math
                                                                                                .PI /
                                                                                        180
                                                                        ) * 80)
                                                                .toFloat(),
                                                y =
                                                        (center.y -
                                                                        kotlin.math.sin(
                                                                                offset2 *
                                                                                        kotlin.math
                                                                                                .PI /
                                                                                        180
                                                                        ) * 80)
                                                                .toFloat()
                                        )
                        )
                }
        }
}

@Composable
private fun OnboardingLogoHeader(colorScheme: ColorScheme, step: Int, isEditMode: Boolean) {
        val scale by
                animateFloatAsState(
                        targetValue = if (step == 1) 1f else 0.88f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "headerScale"
                )
        val infiniteTransition = rememberInfiniteTransition(label = "logoPulse")
        val logoPulse by
                infiniteTransition.animateFloat(
                        initialValue = 0.97f,
                        targetValue = 1.03f,
                        animationSpec =
                                infiniteRepeatable(
                                        tween(2200, easing = FastOutSlowInEasing),
                                        RepeatMode.Reverse
                                ),
                        label = "logoPulse"
                )
        Column(
                modifier =
                        Modifier.fillMaxWidth()
                                .background(
                                        Brush.verticalGradient(
                                                listOf(
                                                        colorScheme.primaryContainer.copy(
                                                                alpha = 0.18f
                                                        ),
                                                        Color.Transparent
                                                )
                                        )
                                )
                                .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
                // Logo in rounded surface — same style as Login page
                Surface(
                        modifier =
                                Modifier.size(80.dp).graphicsLayer {
                                        scaleX = scale * logoPulse
                                        scaleY = scale * logoPulse
                                },
                        shape = RoundedCornerShape(20.dp),
                        color = colorScheme.primaryContainer
                ) {
                        Image(
                                painter = painterResource(R.drawable.wallet_logo),
                                contentDescription = "TrackEasy Logo",
                                modifier = Modifier.padding(16.dp)
                        )
                }
                Spacer(Modifier.height(14.dp))
                // Gradient "TrackEasy" text
                Text(
                        "TrackEasy",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.primary,
                        letterSpacing = 0.5.sp
                )
                Spacer(Modifier.height(4.dp))
                AnimatedContent(
                        targetState = isEditMode,
                        transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(400)) },
                        label = "subtitleSwitch"
                ) { editMode ->
                        Text(
                                if (editMode) "Edit Your Profile" else "Setup Your Profile",
                                fontSize = 14.sp,
                                color = colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                        )
                }
        }
}

@Composable
private fun StepIndicatorRow(currentStep: Int, totalSteps: Int, colorScheme: ColorScheme) {
        Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                for (i in 1..totalSteps) {
                        val isCompleted = i < currentStep
                        val isActive = i == currentStep
                        val circleColor by
                                animateColorAsState(
                                        targetValue =
                                                when {
                                                        isCompleted || isActive ->
                                                                colorScheme.primary
                                                        else -> colorScheme.surfaceVariant
                                                },
                                        animationSpec = tween(400),
                                        label = "circleColor$i"
                                )
                        val textColor by
                                animateColorAsState(
                                        targetValue =
                                                if (isCompleted || isActive) colorScheme.onPrimary
                                                else colorScheme.onSurfaceVariant,
                                        animationSpec = tween(400),
                                        label = "textColor$i"
                                )
                        val circleScale by
                                animateFloatAsState(
                                        targetValue = if (isActive) 1.15f else 1f,
                                        animationSpec = spring(Spring.DampingRatioMediumBouncy),
                                        label = "stepScale$i"
                                )
                        Box(
                                modifier =
                                        Modifier.size(34.dp)
                                                .graphicsLayer {
                                                        scaleX = circleScale
                                                        scaleY = circleScale
                                                }
                                                .clip(CircleShape)
                                                .background(circleColor)
                                                .border(
                                                        width = if (isActive) 2.5.dp else 1.dp,
                                                        color =
                                                                if (isActive) colorScheme.primary
                                                                else colorScheme.outline.copy(0.4f),
                                                        shape = CircleShape
                                                ),
                                contentAlignment = Alignment.Center
                        ) {
                                if (isCompleted) {
                                        Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                        )
                                } else {
                                        Text(
                                                "$i",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = textColor
                                        )
                                }
                        }
                        if (i < totalSteps) {
                                // Connecting line
                                val lineProgress by
                                        animateFloatAsState(
                                                targetValue = if (i < currentStep) 1f else 0f,
                                                animationSpec =
                                                        tween(600, easing = FastOutSlowInEasing),
                                                label = "lineProgress$i"
                                        )
                                Box(
                                        modifier =
                                                Modifier.weight(1f)
                                                        .height(3.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(colorScheme.surfaceVariant)
                                ) {
                                        Box(
                                                modifier =
                                                        Modifier.fillMaxWidth(lineProgress)
                                                                .fillMaxHeight()
                                                                .background(
                                                                        Brush.horizontalGradient(
                                                                                listOf(
                                                                                        colorScheme
                                                                                                .primary,
                                                                                        colorScheme
                                                                                                .secondary
                                                                                )
                                                                        )
                                                                )
                                        )
                                }
                        }
                }
        }
}

@Composable
private fun SuccessAnimation(colorScheme: ColorScheme, onComplete: () -> Unit) {
        val infiniteTransition = rememberInfiniteTransition(label = "success")
        val pulseScale by
                infiniteTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.12f,
                        animationSpec =
                                infiniteRepeatable(
                                        tween(2000, easing = FastOutSlowInEasing),
                                        RepeatMode.Reverse
                                ),
                        label = "pulse"
                )

        val rotation by
                infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec =
                                infiniteRepeatable(
                                        tween(3000, easing = LinearEasing),
                                        RepeatMode.Restart
                                ),
                        label = "rotation"
                )

        Box(
                modifier =
                        Modifier.fillMaxWidth()
                                .heightIn(min = 500.dp)
                                .widthIn(max = 640.dp)
                                .background(
                                        Brush.radialGradient(
                                                listOf(
                                                        colorScheme.primaryContainer.copy(
                                                                alpha = 0.3f
                                                        ),
                                                        Color.Transparent
                                                )
                                        )
                                ),
                contentAlignment = Alignment.Center
        ) {
                // Multiple animated rings
                repeat(3) { index ->
                        Box(
                                modifier =
                                        Modifier.size((300 + index * 40).dp)
                                                .scale(pulseScale - index * 0.02f)
                                                .alpha(0.1f - index * 0.03f)
                                                .clip(CircleShape)
                                                .background(colorScheme.primary)
                        )
                }

                Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                ) {
                        val checkScale = remember { Animatable(0f) }
                        val checkRotation = remember { Animatable(-180f) }

                        LaunchedEffect(Unit) {
                                launch {
                                        checkScale.animateTo(
                                                1f,
                                                spring(
                                                        dampingRatio =
                                                                Spring.DampingRatioMediumBouncy,
                                                        stiffness = 100f
                                                )
                                        )
                                }
                                launch {
                                        checkRotation.animateTo(
                                                0f,
                                                spring(
                                                        dampingRatio =
                                                                Spring.DampingRatioMediumBouncy,
                                                        stiffness = 200f
                                                )
                                        )
                                }
                        }

                        Box(
                                modifier =
                                        Modifier.size(160.dp)
                                                .scale(checkScale.value)
                                                .graphicsLayer { rotationZ = checkRotation.value }
                                                .clip(CircleShape)
                                                .background(
                                                        Brush.radialGradient(
                                                                listOf(
                                                                        Color(0xFF4CAF50),
                                                                        Color(0xFF45A049)
                                                                )
                                                        )
                                                )
                                                .border(
                                                        6.dp,
                                                        Color.White.copy(alpha = 0.3f),
                                                        CircleShape
                                                ),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Success",
                                        tint = Color.White,
                                        modifier = Modifier.size(90.dp)
                                )
                        }

                        Spacer(Modifier.height(48.dp))

                        var textVisible by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) {
                                delay(400)
                                textVisible = true
                        }

                        AnimatedVisibility(
                                visible = textVisible,
                                enter =
                                        fadeIn(tween(800)) +
                                                slideInVertically(
                                                        initialOffsetY = { it / 2 },
                                                        animationSpec =
                                                                spring(
                                                                        dampingRatio =
                                                                                Spring.DampingRatioMediumBouncy
                                                                )
                                                )
                        ) {
                                Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 32.dp)
                                ) {
                                        Text(
                                                "Profile Updated!",
                                                fontSize = 36.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colorScheme.primary,
                                                textAlign = TextAlign.Center,
                                                letterSpacing = 1.sp
                                        )
                                        Spacer(Modifier.height(16.dp))
                                        Text(
                                                "All your changes have been saved successfully",
                                                fontSize = 18.sp,
                                                color = colorScheme.onBackground.copy(0.7f),
                                                textAlign = TextAlign.Center,
                                                lineHeight = 26.sp
                                        )

                                        Spacer(Modifier.height(32.dp))

                                        // Animated checkmark list
                                        listOf("Profile Details", "Wallet Settings", "Preferences")
                                                .forEachIndexed { index, item ->
                                                        var itemVisible by remember {
                                                                mutableStateOf(false)
                                                        }
                                                        LaunchedEffect(Unit) {
                                                                delay(600L + index * 200L)
                                                                itemVisible = true
                                                        }

                                                        AnimatedVisibility(
                                                                visible = itemVisible,
                                                                enter =
                                                                        fadeIn() +
                                                                                slideInHorizontally(
                                                                                        initialOffsetX = {
                                                                                                -it /
                                                                                                        2
                                                                                        }
                                                                                )
                                                        ) {
                                                                Row(
                                                                        verticalAlignment =
                                                                                Alignment
                                                                                        .CenterVertically,
                                                                        modifier =
                                                                                Modifier.padding(
                                                                                        vertical =
                                                                                                8.dp
                                                                                )
                                                                ) {
                                                                        Icon(
                                                                                Icons.Default
                                                                                        .CheckCircle,
                                                                                contentDescription =
                                                                                        null,
                                                                                tint =
                                                                                        Color(
                                                                                                0xFF4CAF50
                                                                                        ),
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                24.dp
                                                                                        )
                                                                        )
                                                                        Spacer(
                                                                                Modifier.width(
                                                                                        12.dp
                                                                                )
                                                                        )
                                                                        Text(
                                                                                item,
                                                                                fontSize = 16.sp,
                                                                                color =
                                                                                        colorScheme
                                                                                                .onBackground
                                                                                                .copy(
                                                                                                        0.8f
                                                                                                )
                                                                        )
                                                                }
                                                        }
                                                }
                                }
                        }
                }
        }

        LaunchedEffect(Unit) {
                delay(3500)
                onComplete()
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Step1Content(
        countries: List<Country>,
        selectedCountry: Country?,
        phone: String,
        salaryDay: Int,
        incomeList: MutableList<IncomeEntry2>,
        sourceOptions: List<String>,
        totalSalary: Int,
        colorScheme: ColorScheme,
        onCountryChange: (Country) -> Unit,
        onPhoneChange: (String) -> Unit,
        onSalaryDayChange: (Int) -> Unit,
        onNext: () -> Unit,
        focusManager: androidx.compose.ui.focus.FocusManager
) {
        Column(modifier = Modifier.fillMaxWidth()) {
                StepTitle("Personal & Income Details", "Step 1 of 4", colorScheme)

                Spacer(Modifier.height(24.dp))

                EditCountryPicker(
                        countries = countries,
                        selected = selectedCountry,
                        onSelect = onCountryChange
                )

                Spacer(Modifier.height(20.dp))

                val phoneLimit = selectedCountry?.phoneLength ?: 15
                OutlinedTextField(
                        value = phone,
                        onValueChange = onPhoneChange,
                        label = { Text("Phone Number") },
                        leadingIcon = {
                                Text(
                                        selectedCountry?.code ?: "+00",
                                        color = colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                )
                        },
                        trailingIcon = {
                                Text(
                                        "${phone.length}/$phoneLimit",
                                        fontSize = 11.sp,
                                        color = colorScheme.onSurfaceVariant
                                )
                        },
                        keyboardOptions =
                                KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next
                                ),
                        keyboardActions =
                                KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colorScheme.primary,
                                        focusedLabelColor = colorScheme.primary
                                )
                )

                Spacer(Modifier.height(16.dp))

                // Salary Credit Date Picker
                var salaryDayExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                        expanded = salaryDayExpanded,
                        onExpandedChange = { salaryDayExpanded = !salaryDayExpanded }
                ) {
                        OutlinedTextField(
                                value =
                                        "${salaryDay}${when(salaryDay) { 1 -> "st" 2 -> "nd" 3 -> "rd" else -> "th" }} of every month",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Salary Credited On") },
                                leadingIcon = {
                                        Icon(
                                                Icons.Default.CalendarMonth,
                                                null,
                                                tint = colorScheme.primary
                                        )
                                },
                                trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(
                                                expanded = salaryDayExpanded
                                        )
                                },
                                supportingText = {
                                        Text(
                                                "Auto-adds salary on this date each month",
                                                fontSize = 11.sp
                                        )
                                },
                                modifier = Modifier.fillMaxWidth().menuAnchor(),
                                shape = RoundedCornerShape(16.dp),
                                colors =
                                        OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = colorScheme.primary,
                                                focusedLabelColor = colorScheme.primary
                                        )
                        )
                        ExposedDropdownMenu(
                                expanded = salaryDayExpanded,
                                onDismissRequest = { salaryDayExpanded = false }
                        ) {
                                (1..28).forEach { day ->
                                        DropdownMenuItem(
                                                text = {
                                                        Text(
                                                                "$day${when(day) { 1 -> "st" 2 -> "nd" 3 -> "rd" else -> "th" }}"
                                                        )
                                                },
                                                onClick = {
                                                        onSalaryDayChange(day)
                                                        salaryDayExpanded = false
                                                },
                                                leadingIcon =
                                                        if (day == salaryDay) {
                                                                {
                                                                        Icon(
                                                                                Icons.Default.Check,
                                                                                null,
                                                                                tint =
                                                                                        colorScheme
                                                                                                .primary
                                                                        )
                                                                }
                                                        } else null
                                        )
                                }
                        }
                }

                Spacer(Modifier.height(20.dp))

                OutlinedTextField(
                        value = selectedCountry?.currency ?: "",
                        onValueChange = {},
                        readOnly = true,
                        enabled = false,
                        label = { Text("Currency") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        disabledBorderColor =
                                                colorScheme.outline.copy(alpha = 0.5f),
                                        disabledTextColor = colorScheme.onSurface
                                )
                )

                Spacer(Modifier.height(28.dp))

                IncomeSourcesCard(
                        incomeList = incomeList,
                        sourceOptions = sourceOptions,
                        totalSalary = totalSalary,
                        currency = selectedCountry?.currency ?: "₹",
                        colorScheme = colorScheme
                )

                Spacer(Modifier.height(32.dp))

                Button(
                        onClick = onNext,
                        modifier = Modifier.fillMaxWidth().height(58.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                        elevation =
                                ButtonDefaults.buttonElevation(
                                        defaultElevation = 4.dp,
                                        pressedElevation = 8.dp
                                )
                ) {
                        Text("Continue", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        Icon(
                                Icons.Default.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                        )
                }
        }
}

// Part 3: Remaining Steps, Components, and Helper Functions

@Composable
private fun Step2Content(
        walletName: String,
        walletColor: Color,
        startingBalance: String,
        selectedCountry: Country?,
        totalSalary: Int,
        colorScheme: ColorScheme,
        onWalletNameChange: (String) -> Unit,
        onColorChange: (Color) -> Unit,
        onBalanceChange: (String) -> Unit,
        onBack: () -> Unit,
        onNext: () -> Unit,
        focusManager: androidx.compose.ui.focus.FocusManager
) {
        Column(modifier = Modifier.fillMaxWidth()) {
                StepTitle("Wallet Configuration", "Step 2 of 4", colorScheme)

                Spacer(Modifier.height(24.dp))

                OutlinedTextField(
                        value = walletName,
                        onValueChange = onWalletNameChange,
                        label = { Text("Wallet Name") },
                        placeholder = { Text("My Savings Wallet") },
                        leadingIcon = {
                                Icon(
                                        Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = colorScheme.primary
                                )
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions =
                                KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colorScheme.primary,
                                        focusedLabelColor = colorScheme.primary
                                )
                )

                Spacer(Modifier.height(28.dp))

                Text(
                        "Choose Wallet Color",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = colorScheme.onSurface
                )
                Spacer(Modifier.height(16.dp))

                WalletColorPicker(
                        selectedColor = walletColor,
                        onColorSelected = onColorChange,
                        colorScheme = colorScheme
                )

                Spacer(Modifier.height(28.dp))

                OutlinedTextField(
                        value = startingBalance,
                        onValueChange = onBalanceChange,
                        label = { Text("Starting Balance") },
                        leadingIcon = {
                                Text(
                                        selectedCountry?.currency ?: "₹",
                                        color = colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                )
                        },
                        keyboardOptions =
                                KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done
                                ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        supportingText = {
                                Text(
                                        "Maximum: ${selectedCountry?.currency ?: ""} $totalSalary",
                                        color = colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp
                                )
                        },
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colorScheme.primary,
                                        focusedLabelColor = colorScheme.primary
                                )
                )

                Spacer(Modifier.height(32.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.weight(1f).height(58.dp),
                                shape = RoundedCornerShape(16.dp)
                        ) {
                                Icon(
                                        Icons.Default.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Back", fontSize = 16.sp)
                        }
                        Button(
                                onClick = onNext,
                                modifier = Modifier.weight(1f).height(58.dp),
                                shape = RoundedCornerShape(16.dp),
                                elevation =
                                        ButtonDefaults.buttonElevation(
                                                defaultElevation = 4.dp,
                                                pressedElevation = 8.dp
                                        )
                        ) {
                                Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                        Icons.Default.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                )
                        }
                }
        }
}

@Composable
private fun Step3Content(
        themeMode: ThemeMode,
        colorScheme: ColorScheme,
        themeViewModel: ThemeViewModel,
        onThemeChange: (ThemeMode) -> Unit,
        onBack: () -> Unit,
        onNext: () -> Unit
) {
        Column(modifier = Modifier.fillMaxWidth()) {
                StepTitle("Theme Preference", "Step 3 of 4", colorScheme)

                Spacer(Modifier.height(24.dp))

                Card(
                        colors =
                                CardDefaults.cardColors(
                                        containerColor =
                                                colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                ) {
                        Column(Modifier.padding(24.dp)) {
                                Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                ) {
                                        Icon(
                                                when (themeMode) {
                                                        ThemeMode.DARK -> Icons.Default.DarkMode
                                                        ThemeMode.LIGHT -> Icons.Default.LightMode
                                                        ThemeMode.AMOLED, ThemeMode.SYSTEM -> Icons.Default.SettingsBrightness
                                                },
                                                contentDescription = null,
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Column {
                                                Text(
                                                        "Appearance",
                                                        fontSize = 18.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colorScheme.onSurface
                                                )
                                                Text(
                                                        "Choose your preferred theme",
                                                        fontSize = 14.sp,
                                                        color = colorScheme.onSurfaceVariant
                                                )
                                        }
                                }

                                Spacer(Modifier.height(24.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        ThemeOptionCard(
                                                selected = themeMode == ThemeMode.LIGHT,
                                                onClick = { onThemeChange(ThemeMode.LIGHT) },
                                                icon = Icons.Default.LightMode,
                                                title = "Light",
                                                description = "Bright & clear",
                                                colorScheme = colorScheme,
                                                modifier = Modifier.weight(1f)
                                        )

                                        ThemeOptionCard(
                                                selected = themeMode == ThemeMode.DARK,
                                                onClick = { onThemeChange(ThemeMode.DARK) },
                                                icon = Icons.Default.DarkMode,
                                                title = "Dark",
                                                description = "Easy on eyes",
                                                colorScheme = colorScheme,
                                                modifier = Modifier.weight(1f)
                                        )

                                        ThemeOptionCard(
                                                selected = themeMode == ThemeMode.AMOLED,
                                                onClick = { onThemeChange(ThemeMode.AMOLED) },
                                                icon = Icons.Default.SettingsBrightness,
                                                title = "AMOLED",
                                                description = "True black",
                                                colorScheme = colorScheme,
                                                modifier = Modifier.weight(1f)
                                        )
                                }
                        }
                }

                Spacer(Modifier.height(32.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.weight(1f).height(58.dp),
                                shape = RoundedCornerShape(16.dp)
                        ) {
                                Icon(
                                        Icons.Default.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Back", fontSize = 16.sp)
                        }
                        Button(
                                onClick = onNext,
                                modifier = Modifier.weight(1f).height(58.dp),
                                shape = RoundedCornerShape(16.dp),
                                elevation =
                                        ButtonDefaults.buttonElevation(
                                                defaultElevation = 4.dp,
                                                pressedElevation = 8.dp
                                        )
                        ) {
                                Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                        Icons.Default.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                )
                        }
                }
        }
}

@Composable
private fun Step4Content(
        nickname: String,
        selectedCountry: Country?,
        walletName: String,
        walletColor: Color,
        themeMode: ThemeMode,
        salaryDay: Int,
        tagline: String,
        colorScheme: ColorScheme,
        onNicknameChange: (String) -> Unit,
        onBack: () -> Unit,
        onSave: () -> Unit,
        focusManager: androidx.compose.ui.focus.FocusManager
) {
        Column(modifier = Modifier.fillMaxWidth()) {
                StepTitle("Final Touch", "Step 4 of 4", colorScheme)
                Spacer(Modifier.height(24.dp))
                // Live nickname preview
                if (nickname.isNotBlank()) {
                        Card(
                                colors =
                                        CardDefaults.cardColors(
                                                containerColor =
                                                        colorScheme.primaryContainer.copy(0.4f)
                                        ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                        ) {
                                Text(
                                        "Hello, $nickname! 👋",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.primary,
                                        modifier = Modifier.padding(16.dp)
                                )
                        }
                }
                OutlinedTextField(
                        value = nickname,
                        onValueChange = onNicknameChange,
                        label = { Text("Your Nickname") },
                        placeholder = { Text("How should we call you?") },
                        leadingIcon = {
                                Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = colorScheme.primary
                                )
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colorScheme.primary,
                                        focusedLabelColor = colorScheme.primary
                                )
                )
                Spacer(Modifier.height(20.dp))
                // Settings Summary Card
                Card(
                        colors =
                                CardDefaults.cardColors(
                                        containerColor =
                                                colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                        "Profile Summary",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = colorScheme.primary,
                                        modifier = Modifier.padding(bottom = 16.dp)
                                )

                                // Country & Currency
                                SummaryRow(
                                        icon = Icons.Default.Public,
                                        label = "Country",
                                        value =
                                                "${selectedCountry?.name ?: "Not set"} (${selectedCountry?.currency ?: ""})",
                                        colorScheme = colorScheme
                                )

                                Divider(modifier = Modifier.padding(vertical = 12.dp).alpha(0.5f))

                                // Wallet Info
                                SummaryRow(
                                        icon = Icons.Default.AccountBalanceWallet,
                                        label = "Main Wallet",
                                        value = walletName.ifBlank { "Not set" },
                                        colorScheme = colorScheme,
                                        iconTint = walletColor
                                )

                                Divider(modifier = Modifier.padding(vertical = 12.dp).alpha(0.5f))

                                val daySuffix =
                                        when (salaryDay) {
                                                1 -> "st"
                                                2 -> "nd"
                                                3 -> "rd"
                                                else -> "th"
                                        }
                                SummaryRow(
                                        icon = Icons.Default.CalendarMonth,
                                        label = "Salary Day",
                                        value = "${salaryDay}$daySuffix of month",
                                        colorScheme = colorScheme
                                )

                                Divider(modifier = Modifier.padding(vertical = 12.dp).alpha(0.5f))

                                // Theme
                                SummaryRow(
                                        icon = when (themeMode) {
                                                ThemeMode.DARK -> Icons.Default.DarkMode
                                                ThemeMode.LIGHT -> Icons.Default.LightMode
                                                ThemeMode.AMOLED, ThemeMode.SYSTEM -> Icons.Default.SettingsBrightness
                                        },
                                        label = "Theme",
                                        value = when (themeMode) {
                                                ThemeMode.DARK -> "Dark Mode"
                                                ThemeMode.LIGHT -> "Light Mode"
                                                ThemeMode.AMOLED -> "AMOLED Dark"
                                                ThemeMode.SYSTEM -> "System Default"
                                        },
                                        colorScheme = colorScheme
                                )
                        }
                }

                Spacer(Modifier.height(32.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.weight(1f).height(58.dp),
                                shape = RoundedCornerShape(16.dp)
                        ) {
                                Icon(
                                        Icons.Default.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Back", fontSize = 16.sp)
                        }
                        Button(
                                onClick = onSave,
                                modifier = Modifier.weight(1f).height(58.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors =
                                        ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF4CAF50)
                                        ),
                                elevation =
                                        ButtonDefaults.buttonElevation(
                                                defaultElevation = 6.dp,
                                                pressedElevation = 10.dp
                                        )
                        ) {
                                Icon(
                                        Icons.Default.Save,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Save Changes", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                }
        }
}

// Helper Components

@Composable
private fun StepTitle(title: String, subtitle: String, colorScheme: ColorScheme) {
        Column {
                Text(
                        subtitle,
                        fontSize = 13.sp,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                        title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface
                )
        }
}

@Composable
private fun WalletColorPicker(
        selectedColor: Color,
        onColorSelected: (Color) -> Unit,
        colorScheme: ColorScheme
) {
        val colors =
                listOf(
                        colorScheme.primary,
                        Color(0xFF0D9488), // Teal
                        Color(0xFF2563EB), // Blue
                        Color(0xFF7C3AED), // Purple
                        Color(0xFFE11D48)  // Rose
                )

        LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
        ) {
                items(colors.size) { index ->
                        val color = colors[index]
                        val isSelected = selectedColor == color
                        val scale by
                                animateFloatAsState(
                                        targetValue = if (isSelected) 1.1f else 1f,
                                        animationSpec =
                                                spring(
                                                        dampingRatio =
                                                                Spring.DampingRatioMediumBouncy
                                                ),
                                        label = "colorScale"
                                )

                        Box(
                                modifier =
                                        Modifier.size(56.dp)
                                                .scale(scale)
                                                .clip(CircleShape)
                                                .background(color)
                                                .border(
                                                        width = if (isSelected) 4.dp else 2.dp,
                                                        color =
                                                                if (isSelected) Color.White
                                                                else Color.White.copy(alpha = 0.3f),
                                                        shape = CircleShape
                                                )
                                                .clickable { onColorSelected(color) },
                                contentAlignment = Alignment.Center
                        ) {
                                AnimatedVisibility(
                                        visible = isSelected,
                                        enter = scaleIn() + fadeIn(),
                                        exit = scaleOut() + fadeOut()
                                ) {
                                        Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(28.dp)
                                        )
                                }
                        }
                }
        }
}

@Composable
private fun ThemeOptionCard(
        selected: Boolean,
        onClick: () -> Unit,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        title: String,
        description: String,
        colorScheme: ColorScheme,
        modifier: Modifier = Modifier
) {
        val scale by
                animateFloatAsState(
                        targetValue = if (selected) 1.02f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "themeScale"
                )

        Card(
                onClick = onClick,
                modifier = modifier.height(140.dp).scale(scale),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor =
                                        if (selected)
                                                colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else colorScheme.surface
                        ),
                border =
                        BorderStroke(
                                width = if (selected) 3.dp else 1.dp,
                                color =
                                        if (selected) colorScheme.primary
                                        else colorScheme.outline.copy(alpha = 0.3f)
                        ),
                elevation =
                        CardDefaults.cardElevation(defaultElevation = if (selected) 8.dp else 2.dp)
        ) {
                Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                ) {
                        Icon(
                                icon,
                                contentDescription = null,
                                tint =
                                        if (selected) colorScheme.primary
                                        else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                                title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) colorScheme.primary else colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                                description,
                                fontSize = 12.sp,
                                color = colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                        )
                }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IncomeSourcesCard(
        incomeList: MutableList<IncomeEntry2>,
        sourceOptions: List<String>,
        totalSalary: Int,
        currency: String,
        colorScheme: ColorScheme
) {
        Card(
                colors =
                        CardDefaults.cardColors(
                                containerColor = colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                shape = RoundedCornerShape(20.dp)
        ) {
                Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Column {
                                        Text(
                                                "Income Sources",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 18.sp,
                                                color = colorScheme.onSurface
                                        )
                                        Text(
                                                "${incomeList.size} source${if (incomeList.size != 1) "s" else ""}",
                                                fontSize = 13.sp,
                                                color = colorScheme.onSurfaceVariant
                                        )
                                }
                                Card(
                                        colors =
                                                CardDefaults.cardColors(
                                                        containerColor =
                                                                colorScheme.primaryContainer
                                                ),
                                        shape = RoundedCornerShape(12.dp)
                                ) {
                                        Text(
                                                "Total: $currency $totalSalary",
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 16.sp,
                                                color = colorScheme.primary,
                                                modifier =
                                                        Modifier.padding(
                                                                horizontal = 16.dp,
                                                                vertical = 8.dp
                                                        )
                                        )
                                }
                        }

                        Spacer(Modifier.height(16.dp))

                        incomeList.forEachIndexed { idx, entry ->
                                key(entry.id) {
                                        EditIncomeRow(
                                                entry = entry,
                                                sourceOptions = sourceOptions,
                                                currency = currency,
                                                onSourceChange = {
                                                        incomeList[idx] = entry.copy(source = it)
                                                },
                                                onAmountChange = {
                                                        incomeList[idx] = entry.copy(amount = it)
                                                },
                                                onDelete = { incomeList.removeAt(idx) }
                                        )
                                        if (idx < incomeList.size - 1)
                                                Spacer(Modifier.height(12.dp))
                                }
                        }

                        if (incomeList.isEmpty()) {
                                Box(
                                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                        Icons.Default.Add,
                                                        contentDescription = null,
                                                        tint =
                                                                colorScheme.onSurfaceVariant.copy(
                                                                        alpha = 0.5f
                                                                ),
                                                        modifier = Modifier.size(48.dp)
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Text(
                                                        "No income sources added",
                                                        color = colorScheme.onSurfaceVariant
                                                )
                                        }
                                }
                        }

                        Spacer(Modifier.height(16.dp))

                        OutlinedButton(
                                onClick = {
                                        val newId = (incomeList.maxOfOrNull { it.id } ?: -1) + 1
                                        incomeList.add(IncomeEntry2(newId, "Job", ""))
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                        ) {
                                Icon(Icons.Default.Add, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add Income Source", fontWeight = FontWeight.Medium)
                        }
                }
        }
}

private data class IncomeEntry(val id: Int, val source: String, val amount: String)

// Part 4: Remaining Components and Helper Functions (Final)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditCountryPicker(
        countries: List<Country>,
        selected: Country?,
        onSelect: (Country) -> Unit
) {
        var showSheet by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }

        // Trigger field - wrapped in Box so click opens sheet even though TextField is readOnly
        Box(modifier = Modifier.fillMaxWidth().clickable { showSheet = true }) {
                OutlinedTextField(
                        value = selected?.let { "${it.code} ${it.name}" } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        enabled = false,
                        label = { Text("Select Country") },
                        leadingIcon = {
                                Icon(
                                        Icons.Default.Public,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                )
                        },
                        trailingIcon = {
                                Icon(
                                        if (showSheet) Icons.Default.KeyboardArrowUp
                                        else Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                                        disabledBorderColor = MaterialTheme.colorScheme.outline,
                                        disabledLabelColor =
                                                MaterialTheme.colorScheme.onSurfaceVariant,
                                        disabledLeadingIconColor =
                                                MaterialTheme.colorScheme.primary,
                                        disabledTrailingIconColor =
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                )
                )
        }

        if (showSheet) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                        onDismissRequest = {
                                showSheet = false
                                searchQuery = ""
                        },
                        sheetState = sheetState,
                        containerColor = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                ) {
                        Column(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                                .heightIn(max = 500.dp)
                        ) {
                                // Header
                                Text(
                                        "Select Country",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                )

                                // Search bar
                                OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Search country or code...") },
                                        leadingIcon = {
                                                Icon(
                                                        Icons.Default.Search,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                )
                                        },
                                        trailingIcon = {
                                                if (searchQuery.isNotEmpty()) {
                                                        IconButton(onClick = { searchQuery = "" }) {
                                                                Icon(
                                                                        Icons.Default.Clear,
                                                                        contentDescription =
                                                                                "Clear",
                                                                        tint =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant
                                                                )
                                                        }
                                                }
                                        },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        colors =
                                                OutlinedTextFieldDefaults.colors(
                                                        focusedBorderColor =
                                                                MaterialTheme.colorScheme.primary,
                                                        focusedLabelColor =
                                                                MaterialTheme.colorScheme.primary
                                                )
                                )

                                Spacer(Modifier.height(12.dp))

                                // Filtered country list
                                val filtered =
                                        remember(searchQuery, countries) {
                                                if (searchQuery.isBlank()) countries
                                                else
                                                        countries.filter {
                                                                it.name.contains(
                                                                        searchQuery,
                                                                        ignoreCase = true
                                                                ) ||
                                                                        it.code.contains(
                                                                                searchQuery,
                                                                                ignoreCase = true
                                                                        )
                                                        }
                                        }

                                LazyColumn(
                                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                                ) {
                                        items(filtered.size) { index ->
                                                val country = filtered[index]
                                                val isSelected = country.name == selected?.name
                                                Card(
                                                        onClick = {
                                                                onSelect(country)
                                                                showSheet = false
                                                                searchQuery = ""
                                                        },
                                                        modifier =
                                                                Modifier.fillMaxWidth()
                                                                        .padding(vertical = 3.dp),
                                                        shape = RoundedCornerShape(12.dp),
                                                        colors =
                                                                CardDefaults.cardColors(
                                                                        containerColor =
                                                                                if (isSelected)
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primaryContainer
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.5f
                                                                                                )
                                                                                else
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .surface
                                                                ),
                                                        border =
                                                                if (isSelected)
                                                                        BorderStroke(
                                                                                1.5.dp,
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .primary
                                                                        )
                                                                else null
                                                ) {
                                                        Row(
                                                                modifier =
                                                                        Modifier.fillMaxWidth()
                                                                                .padding(
                                                                                        horizontal =
                                                                                                16.dp,
                                                                                        vertical =
                                                                                                14.dp
                                                                                ),
                                                                verticalAlignment =
                                                                        Alignment.CenterVertically
                                                        ) {
                                                                Text(
                                                                        country.code,
                                                                        fontSize = 14.sp,
                                                                        fontWeight =
                                                                                FontWeight.Bold,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .primary,
                                                                        modifier =
                                                                                Modifier.width(
                                                                                        52.dp
                                                                                )
                                                                )
                                                                Text(
                                                                        country.name,
                                                                        fontSize = 15.sp,
                                                                        fontWeight =
                                                                                if (isSelected)
                                                                                        FontWeight
                                                                                                .SemiBold
                                                                                else
                                                                                        FontWeight
                                                                                                .Normal,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurface,
                                                                        modifier =
                                                                                Modifier.weight(1f)
                                                                )
                                                                Text(
                                                                        country.currency,
                                                                        fontSize = 13.sp,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant
                                                                )
                                                                if (isSelected) {
                                                                        Spacer(Modifier.width(8.dp))
                                                                        Icon(
                                                                                Icons.Default.Check,
                                                                                contentDescription =
                                                                                        null,
                                                                                tint =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primary,
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                20.dp
                                                                                        )
                                                                        )
                                                                }
                                                        }
                                                }
                                        }

                                        if (filtered.isEmpty()) {
                                                item {
                                                        Box(
                                                                Modifier.fillMaxWidth()
                                                                        .padding(vertical = 32.dp),
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                Column(
                                                                        horizontalAlignment =
                                                                                Alignment
                                                                                        .CenterHorizontally
                                                                ) {
                                                                        Icon(
                                                                                Icons.Default
                                                                                        .SearchOff,
                                                                                contentDescription =
                                                                                        null,
                                                                                tint =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.5f
                                                                                                ),
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                40.dp
                                                                                        )
                                                                        )
                                                                        Spacer(
                                                                                Modifier.height(
                                                                                        8.dp
                                                                                )
                                                                        )
                                                                        Text(
                                                                                "No countries found",
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant
                                                                        )
                                                                }
                                                        }
                                                }
                                        }
                                }

                                Spacer(Modifier.height(16.dp))
                        }
                }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditIncomeRow(
        entry: IncomeEntry2,
        sourceOptions: List<String>,
        currency: String,
        onSourceChange: (String) -> Unit,
        onAmountChange: (String) -> Unit,
        onDelete: () -> Unit
) {
        var expanded by remember { mutableStateOf(false) }
        var selectedOption by
                remember(entry.source) {
                        mutableStateOf(if (entry.source in sourceOptions) entry.source else "Other")
                }
        var customSource by remember {
                mutableStateOf(if (entry.source !in sourceOptions) entry.source else "")
        }

        LaunchedEffect(entry.source) {
                if (entry.source in sourceOptions) {
                        selectedOption = entry.source
                } else {
                        selectedOption = "Other"
                        customSource = entry.source
                }
        }

        val scale = remember { Animatable(0.8f) }
        LaunchedEffect(Unit) {
                scale.animateTo(
                        1f,
                        animationSpec =
                                spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = 300f
                                )
                )
        }

        Card(
                modifier = Modifier.fillMaxWidth().scale(scale.value),
                shape = RoundedCornerShape(16.dp),
                colors =
                        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border =
                        BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        )
        ) {
                Column(Modifier.padding(16.dp)) {
                        Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                ExposedDropdownMenuBox(
                                        expanded = expanded,
                                        onExpandedChange = { expanded = it },
                                        modifier = Modifier.weight(1f)
                                ) {
                                        OutlinedTextField(
                                                value =
                                                        if (selectedOption == "Other") customSource
                                                        else selectedOption,
                                                onValueChange = {
                                                        if (selectedOption == "Other") {
                                                                val limited =
                                                                        if (it.length <= 15) it
                                                                        else it.take(15)
                                                                customSource = limited
                                                                onSourceChange(limited)
                                                        }
                                                },
                                                readOnly = selectedOption != "Other",
                                                label = { Text("Source", fontSize = 14.sp) },
                                                leadingIcon = {
                                                        Icon(
                                                                Icons.Default.Category,
                                                                contentDescription = null,
                                                                tint =
                                                                        MaterialTheme.colorScheme
                                                                                .primary,
                                                                modifier = Modifier.size(20.dp)
                                                        )
                                                },
                                                trailingIcon = {
                                                        ExposedDropdownMenuDefaults.TrailingIcon(
                                                                expanded = expanded
                                                        )
                                                },
                                                modifier = Modifier.menuAnchor().fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp),
                                                singleLine = true,
                                                colors =
                                                        OutlinedTextFieldDefaults.colors(
                                                                focusedBorderColor =
                                                                        MaterialTheme.colorScheme
                                                                                .primary,
                                                                focusedLabelColor =
                                                                        MaterialTheme.colorScheme
                                                                                .primary
                                                        )
                                        )
                                        ExposedDropdownMenu(
                                                expanded = expanded,
                                                onDismissRequest = { expanded = false }
                                        ) {
                                                sourceOptions.forEach { opt ->
                                                        DropdownMenuItem(
                                                                text = { Text(opt) },
                                                                onClick = {
                                                                        selectedOption = opt
                                                                        if (opt != "Other") {
                                                                                onSourceChange(opt)
                                                                        } else {
                                                                                customSource = ""
                                                                        }
                                                                        expanded = false
                                                                },
                                                                leadingIcon = {
                                                                        Icon(
                                                                                when (opt) {
                                                                                        "Job" ->
                                                                                                Icons.Default
                                                                                                        .Work
                                                                                        "Freelancing" ->
                                                                                                Icons.Default
                                                                                                        .Laptop
                                                                                        "Business" ->
                                                                                                Icons.Default
                                                                                                        .Business
                                                                                        "Investment" ->
                                                                                                Icons.Default
                                                                                                        .TrendingUp
                                                                                        else ->
                                                                                                Icons.Default
                                                                                                        .MoreHoriz
                                                                                },
                                                                                contentDescription =
                                                                                        null,
                                                                                tint =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primary,
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                20.dp
                                                                                        )
                                                                        )
                                                                }
                                                        )
                                                }
                                        }
                                }

                                Card(
                                        onClick = onDelete,
                                        shape = CircleShape,
                                        colors =
                                                CardDefaults.cardColors(
                                                        containerColor =
                                                                MaterialTheme.colorScheme
                                                                        .errorContainer
                                                ),
                                        modifier = Modifier.size(48.dp)
                                ) {
                                        Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Delete",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(22.dp)
                                                )
                                        }
                                }
                        }

                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                                value = entry.amount,
                                onValueChange = {
                                        if (it.all(Char::isDigit) && it.length <= 10)
                                                onAmountChange(it)
                                },
                                label = { Text("Amount", fontSize = 14.sp) },
                                leadingIcon = {
                                        Text(
                                                currency,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                        )
                                },
                                keyboardOptions =
                                        KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors =
                                        OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor =
                                                        MaterialTheme.colorScheme.primary,
                                                focusedLabelColor =
                                                        MaterialTheme.colorScheme.primary
                                        )
                        )
                }
        }
}

@Composable
private fun SummaryRow(
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        label: String,
        value: String,
        colorScheme: ColorScheme,
        iconTint: Color = colorScheme.primary
) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Card(
                        colors =
                                CardDefaults.cardColors(
                                        containerColor =
                                                colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(36.dp)
                ) {
                        Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                        ) {
                                Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(20.dp)
                                )
                        }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                        Text(label, fontSize = 13.sp, color = colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        Text(
                                value,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface
                        )
                }
        }
}

// Save Function
private fun saveUserData(
        context: Context,
        auth: FirebaseAuth,
        firestore: FirebaseFirestore,
        coroutineScope: CoroutineScope,
        selectedCountry: Country?,
        phone: String,
        salaryDay: Int,
        incomeList: MutableList<IncomeEntry2>,
        walletName: String,
        walletColor: Color,
        startingBalance: String,
        themeMode: ThemeMode,
        nickname: String,
        tagline: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
) {
        if (nickname.isBlank()) {
                onError("Please enter a nickname")
                return
        }

        val uid = auth.currentUser?.uid
        if (uid == null) {
                onError("User not authenticated")
                return
        }

        val salaryMap =
                incomeList.filter { it.source.isNotBlank() && it.amount.isNotBlank() }.associate {
                        it.source to it.amount
                }

        val updated =
                hashMapOf<String, Any>(
                        "country" to (selectedCountry?.name ?: ""),
                        "phone" to "${selectedCountry?.code ?: ""} $phone",
                        "currency" to (selectedCountry?.currency ?: ""),
                        "walletName" to walletName,
                        "walletColor" to String.format("#%06X", 0xFFFFFF and walletColor.toArgb()),
                        "startingBalance" to startingBalance,
                        "theme" to themeMode.name.lowercase(),
                        "nickname" to nickname,
                        "tagline" to tagline,
                        "notificationsEnabled" to true,
                        "salaryDay" to salaryDay
                )

        firestore
                .collection("users")
                .document(uid)
                .set(updated, SetOptions.merge())
                .addOnSuccessListener {
                        firestore
                                .collection("users")
                                .document(uid)
                                .update("salary", salaryMap)
                                .addOnSuccessListener {
                                        coroutineScope.launch {
                                                DataStoreManager(context)
                                                        .saveNotificationsEnabled(true)
                                        }

                                        // Schedule worker with user-chosen salary day
                                        scheduleNextMonthlySalary(context, uid, salaryDay)

                                        // Try to update existing recurrence if they have one
                                        coroutineScope.launch {
                                                try {
                                                        val totalSalary =
                                                                incomeList.sumOf {
                                                                        it.amount.toIntOrNull() ?: 0
                                                                }
                                                        val recurrencesRef =
                                                                firestore
                                                                        .collection("users")
                                                                        .document(uid)
                                                                        .collection("recurrences")
                                                        val snapshot =
                                                                recurrencesRef
                                                                        .whereEqualTo(
                                                                                "recurrOnboard_title",
                                                                                "Monthly Salary (Auto)"
                                                                        )
                                                                        .get()
                                                                        .await()

                                                        if (!snapshot.isEmpty) {
                                                                val docId =
                                                                        snapshot.documents.first()
                                                                                .id
                                                                val cal =
                                                                        Calendar.getInstance()
                                                                                .apply {
                                                                                        add(
                                                                                                Calendar.MONTH,
                                                                                                1
                                                                                        )
                                                                                        set(
                                                                                                Calendar.DAY_OF_MONTH,
                                                                                                salaryDay
                                                                                                        .coerceIn(
                                                                                                                1,
                                                                                                                28
                                                                                                        )
                                                                                        )
                                                                                }
                                                                val sdf =
                                                                        java.text.SimpleDateFormat(
                                                                                "yyyy-MM-dd",
                                                                                java.util.Locale
                                                                                        .getDefault()
                                                                        )
                                                                val startDateIso =
                                                                        sdf.format(cal.time)

                                                                recurrencesRef
                                                                        .document(docId)
                                                                        .update(
                                                                                mapOf(
                                                                                        "recurrOnboard_amount" to
                                                                                                totalSalary,
                                                                                        "recurrOnboard_startDate" to
                                                                                                startDateIso,
                                                                                        "recurrOnboard_timeOfDay" to
                                                                                                "16:00"
                                                                                )
                                                                        )
                                                                        .await()
                                                        } else if (totalSalary > 0) {
                                                                // Create recurrence if it doesn't
                                                                // exist
                                                                val cal =
                                                                        Calendar.getInstance()
                                                                                .apply {
                                                                                        add(
                                                                                                Calendar.MONTH,
                                                                                                1
                                                                                        )
                                                                                        set(
                                                                                                Calendar.DAY_OF_MONTH,
                                                                                                salaryDay
                                                                                                        .coerceIn(
                                                                                                                1,
                                                                                                                28
                                                                                                        )
                                                                                        )
                                                                                }
                                                                val sdf =
                                                                        java.text.SimpleDateFormat(
                                                                                "yyyy-MM-dd",
                                                                                java.util.Locale
                                                                                        .getDefault()
                                                                        )
                                                                val startDateIso =
                                                                        sdf.format(cal.time)
                                                                val recurrTemplate =
                                                                        hashMapOf<String, Any>(
                                                                                "recurrOnboard_ownerId" to
                                                                                        uid,
                                                                                "recurrOnboard_title" to
                                                                                        "Monthly Salary (Auto)",
                                                                                "recurrOnboard_amount" to
                                                                                        totalSalary,
                                                                                "recurrOnboard_currency" to
                                                                                        (selectedCountry
                                                                                                ?.currency
                                                                                                ?: "INR"),
                                                                                "recurrOnboard_category" to
                                                                                        "Income",
                                                                                "recurrOnboard_startDate" to
                                                                                        startDateIso,
                                                                                "recurrOnboard_timeOfDay" to
                                                                                        "16:00",
                                                                                "recurrOnboard_timezone" to
                                                                                        "Asia/Kolkata",
                                                                                "recurrOnboard_rule" to
                                                                                        mapOf(
                                                                                                "freq" to
                                                                                                        "MONTHLY",
                                                                                                "interval" to
                                                                                                        1
                                                                                        ),
                                                                                "recurrOnboard_status" to
                                                                                        "active",
                                                                                "recurrOnboard_createdAt" to
                                                                                        com.google
                                                                                                .firebase
                                                                                                .Timestamp
                                                                                                .now()
                                                                        )
                                                                recurrencesRef
                                                                        .add(recurrTemplate)
                                                                        .await()
                                                        }
                                                } catch (e: Exception) {
                                                        android.util.Log.e(
                                                                "EditOnboardingActivity",
                                                                "Error creating recurrence template",
                                                                e
                                                        )
                                                }
                                        }

                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                if (ContextCompat.checkSelfPermission(
                                                                context,
                                                                Manifest.permission
                                                                        .POST_NOTIFICATIONS
                                                        ) != PackageManager.PERMISSION_GRANTED
                                                ) {
                                                        ActivityCompat.requestPermissions(
                                                                context as ComponentActivity,
                                                                arrayOf(
                                                                        Manifest.permission
                                                                                .POST_NOTIFICATIONS
                                                                ),
                                                                1001
                                                        )
                                                }
                                        }

                                        onSuccess()
                                }
                                .addOnFailureListener { e ->
                                        onError("Failed to update salary: ${e.message}")
                                }
                }
                .addOnFailureListener { e -> onError("Update failed: ${e.message}") }
}

// Extension function for Canvas
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCircle(
        brush: Brush,
        radius: Float,
        center: androidx.compose.ui.geometry.Offset
) {
        drawCircle(brush = brush, radius = radius, center = center)
}
