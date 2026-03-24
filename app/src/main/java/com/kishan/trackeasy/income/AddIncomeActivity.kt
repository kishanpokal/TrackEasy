package com.kishan.trackeasy.income

import com.kishan.trackeasy.data.UserPreferences

import android.app.DatePickerDialog
import android.os.Build
import android.os.Bundle
import android.content.Intent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.flow.first
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.kishan.trackeasy.AdConfig

/* ============================================================
   CONSTANTS
   ============================================================ */
object IncomeValidationLimits {
    const val MAX_AMOUNT = 9_999_999.99
    const val MIN_AMOUNT = 0.01
    const val MAX_SOURCE_LENGTH = 30
    const val MAX_NOTE_LENGTH = 200
}

/* ============================================================
   DATA CLASSES
   ============================================================ */
// Removed hardcoded income categories

/* ============================================================
   ACTIVITY
   ============================================================ */
class AddIncomeActivity : ComponentActivity() {
    private var interstitialAd: InterstitialAd? = null

    private fun loadInterstitialAd() {
        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(
            this,
            AdConfig.interstitialId,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                }
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    interstitialAd = null
                }
            }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadInterstitialAd()

        // Let Compose handle window insets
        WindowCompat.setDecorFitsSystemWindows(window, false)

        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("AddIncomeActivity", "Could not hide navigation bar: ${e.message}")
        }

        val userPreferences = UserPreferences(this)

        setContent {
            var settingsLoaded by remember { mutableStateOf(false) }
            var userTheme by remember { mutableStateOf("light") }
            var currency by remember { mutableStateOf("₹") }
            var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
            var userType by remember { mutableStateOf("normal") }

            LaunchedEffect(Unit) {
                try {
                    val settings = userPreferences.getUserSettings()
                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    if (uid != null) {
                        val doc = FirebaseFirestore.getInstance().collection("users").document(uid).get().await()
                        if (doc.exists()) {
                            currency = doc.getString("currency") ?: settings.preferredCurrency ?: "₹"
                            userTheme = doc.getString("theme") ?: "light"
                            userType = doc.getString("userType") ?: "normal"
                        } else currency = settings.preferredCurrency ?: "₹"
                    } else currency = settings.preferredCurrency ?: "₹"

                    settings.preferredWalletColor?.let { colorHex ->
                        try { walletColor = Color(colorHex.toColorInt()) } catch (_: Exception) {}
                    }
                } catch (e: Exception) {
                    val settings = userPreferences.getUserSettings()
                    currency = settings.preferredCurrency ?: "₹"
                } finally { settingsLoaded = true }
            }

            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    FirebaseFirestore.getInstance().collection("users").document(uid).addSnapshotListener { doc, _ ->
                        if (doc != null && doc.exists()) {
                            userTheme = doc.getString("theme") ?: "light"
                            currency = doc.getString("currency") ?: currency
                            userType = doc.getString("userType") ?: "normal"
                        }
                    }
                }
            }

            if (!settingsLoaded) {
                LoadingScreen(walletColor)
            } else {
                val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
                val repository = remember { com.kishan.trackeasy.data.CategoryRepository() }
                val factory = remember { com.kishan.trackeasy.viewmodel.CategoryViewModelFactory(repository, currentUid, userType) }
                val viewModel: com.kishan.trackeasy.viewmodel.CategoryViewModel = androidx.lifecycle.ViewModelProvider(this, factory)[com.kishan.trackeasy.viewmodel.CategoryViewModel::class.java]
                val categories by viewModel.incomeCategories.collectAsStateWithLifecycle(initialValue = emptyList())

                TrackEasyTheme(themeMode = when (userTheme) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }) {
                    AddIncomeScreen(
                        categories = categories,
                        onManageCategories = {
                            startActivity(Intent(this@AddIncomeActivity, com.kishan.trackeasy.categories.ManageCategoriesActivity::class.java).apply {
                                putExtra("INITIAL_TAB", "income")
                            })
                        },
                        currency = currency,
                        walletColor = walletColor,
                        onBack = {
                            finish()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                            } else {
                                @Suppress("DEPRECATION")
                                overridePendingTransition(0, 0)
                            }
                        },
                        onSaved = {
                            CoroutineScope(Dispatchers.Main).launch {
                                val todayStr = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
                                val lastDate = userPreferences.lastInterstitialWatchDateFlow.first()
                                var adsWatched = userPreferences.interstitialsWatchedTodayFlow.first()
                                if (todayStr != lastDate) {
                                    adsWatched = 0
                                    userPreferences.setLastInterstitialWatchDate(todayStr)
                                }

                                if (interstitialAd != null && adsWatched < 3 && userType.lowercase() != "pro") {
                                    interstitialAd?.fullScreenContentCallback = object : FullScreenContentCallback() {
                                        override fun onAdDismissedFullScreenContent() {
                                            interstitialAd = null
                                            CoroutineScope(Dispatchers.IO).launch {
                                                userPreferences.setInterstitialsWatchedToday(adsWatched + 1)
                                            }
                                            setResult(RESULT_OK)
                                            finish()
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                                            } else {
                                                @Suppress("DEPRECATION")
                                                overridePendingTransition(0, 0)
                                            }
                                        }
                                        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                                            interstitialAd = null
                                            setResult(RESULT_OK)
                                            finish()
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                                            } else {
                                                @Suppress("DEPRECATION")
                                                overridePendingTransition(0, 0)
                                            }
                                        }
                                    }
                                    interstitialAd?.show(this@AddIncomeActivity)
                                } else {
                                    setResult(RESULT_OK)
                                    finish()
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                                    } else {
                                        @Suppress("DEPRECATION")
                                        overridePendingTransition(0, 0)
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.navigationBars())
        } catch (_: Exception) { }
    }
}

/* ============================================================
   LOADING SCREEN
   ============================================================ */
@Composable
private fun LoadingScreen(color: Color) {
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(50.dp), color = color, strokeWidth = 4.dp)
    }
}

/* ============================================================
   MAIN ADD INCOME SCREEN — REDESIGNED
   ============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddIncomeScreen(
    categories: List<com.kishan.trackeasy.models.Category>,
    onManageCategories: () -> Unit,
    currency: String,
    walletColor: Color,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    val amountFocus = remember { FocusRequester() }
    val sourceFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }

    var amount by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("Salary") }
    var source by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    // Staggered Animation State
    var startAnimations by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(100)
        startAnimations = true
        val cal = Calendar.getInstance()
        date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)

        // Wait for AnimatedVisibility to compose the TextField before requesting focus
        delay(300)
        try {
            amountFocus.requestFocus()
        } catch (e: Exception) {
            Log.w("AddIncome", "Focus skipped: ${e.message}")
        }
    }

    Scaffold(
        topBar = { IncomeTopBar(onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Subtle Background Mesh
            AnimatedBackgroundMeshIncome()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // 1. Amount
                AddIncomeAnimatedEntry(visible = startAnimations, delay = 100) {
                    AmountInputSectionIncome(
                        amount = amount,
                        currency = currency,
                        onAmountChange = { if (it.isEmpty() || it.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) amount = it },
                        amountFocusRequester = amountFocus,
                        onNext = { sourceFocus.requestFocus() }
                    )
                }

                Spacer(Modifier.height(24.dp))

                // 2. Category
                AddIncomeAnimatedEntry(visible = startAnimations, delay = 200) {
                    CategorySectionIncome(
                        categories = categories,
                        selectedCategory = selectedCategory,
                        onCategoryClick = {
                            keyboard?.hide()
                            focusManager.clearFocus(true)
                            showCategoryPicker = true
                        }
                    )
                }

                Spacer(Modifier.height(16.dp))

                // 3. Details
                AddIncomeAnimatedEntry(visible = startAnimations, delay = 300) {
                    DetailsSectionIncome(
                        date = date,
                        source = source,
                        note = note,
                        onDateClick = {
                            val cal = Calendar.getInstance()
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    cal.set(y, m, d)
                                    date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
                                },
                                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        onSourceChange = { if (it.length <= IncomeValidationLimits.MAX_SOURCE_LENGTH) source = it },
                        onNoteChange = { if (it.length <= IncomeValidationLimits.MAX_NOTE_LENGTH) note = it },
                        sourceFocusRequester = sourceFocus,
                        noteFocusRequester = noteFocus,
                        onNextSource = { noteFocus.requestFocus() },
                        onDone = {
                            keyboard?.hide()
                            focusManager.clearFocus(true)
                        }
                    )
                }

                Spacer(Modifier.height(40.dp))

                // 4. Save Button
                AddIncomeAnimatedEntry(visible = startAnimations, delay = 400) {
                    SaveButtonIncome(
                        isSaving = isSaving,
                        enabled = amount.isNotEmpty() && source.isNotBlank() && !isSaving,
                        walletColor = walletColor,
                        onClick = {
                            keyboard?.hide()
                            focusManager.clearFocus(true)
                            validateAndSaveIncome(
                                context = context,
                                scope = scope,
                                amount = amount,
                                source = source,
                                note = note,
                                currency = currency,
                                selectedCategory = selectedCategory,
                                date = date,
                                onSavingState = { isSaving = it },
                                onSaved = onSaved
                            )
                        }
                    )
                }
                Spacer(Modifier.height(40.dp))
            }
        }

        if (showCategoryPicker) {
            CategoryBottomSheetIncome(
                categories = categories,
                onManageCategories = {
                    showCategoryPicker = false
                    onManageCategories()
                },
                selectedCategory = selectedCategory,
                onCategorySelected = {
                    selectedCategory = it
                    showCategoryPicker = false
                },
                onDismiss = { showCategoryPicker = false }
            )
        }
    }
}

/* ============================================================
   BACKGROUND ANIMATION
   ============================================================ */
@Composable
private fun AnimatedBackgroundMeshIncome() {
    val infiniteTransition = rememberInfiniteTransition()
    val alphaAnim by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Reverse)
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xFF4CAF50).copy(alpha = 0.1f * alphaAnim), Color.Transparent)),
            radius = size.width * 0.8f,
            center = Offset(size.width * 0.5f, size.height * 0.15f)
        )
    }
}

@Composable
private fun AddIncomeAnimatedEntry(visible: Boolean, delay: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { 60 }, animationSpec = tween(600, delayMillis = delay, easing = FastOutSlowInEasing)) +
                fadeIn(animationSpec = tween(600, delayMillis = delay))
    ) { content() }
}

/* ============================================================
   VALIDATION + SAVE HELPERS
   ============================================================ */
private fun validateAndSaveIncome(
    context: android.content.Context,
    scope: CoroutineScope,
    amount: String,
    source: String,
    note: String,
    currency: String,
    selectedCategory: String,
    date: String,
    onSavingState: (Boolean) -> Unit,
    onSaved: () -> Unit
) {
    val cleanAmount = amount.replace(",", "").toDoubleOrNull()

    when {
        cleanAmount == null -> { Toast.makeText(context, "Enter a valid amount", Toast.LENGTH_SHORT).show(); return }
        cleanAmount <= 0.0 -> { Toast.makeText(context, "Amount must be greater than 0", Toast.LENGTH_SHORT).show(); return }
        cleanAmount < IncomeValidationLimits.MIN_AMOUNT -> { Toast.makeText(context, "Amount is too small", Toast.LENGTH_SHORT).show(); return }
        cleanAmount > IncomeValidationLimits.MAX_AMOUNT -> { Toast.makeText(context, "Amount exceeds maximum allowed", Toast.LENGTH_SHORT).show(); return }
        source.trim().isEmpty() -> { Toast.makeText(context, "Please enter a source", Toast.LENGTH_SHORT).show(); return }
        source.trim().length > IncomeValidationLimits.MAX_SOURCE_LENGTH -> { Toast.makeText(context, "Source is too long", Toast.LENGTH_SHORT).show(); return }
        note.length > IncomeValidationLimits.MAX_NOTE_LENGTH -> { Toast.makeText(context, "Note is too long", Toast.LENGTH_SHORT).show(); return }
    }

    val uid = FirebaseAuth.getInstance().currentUser?.uid
    if (uid == null) { Toast.makeText(context, "Please sign in", Toast.LENGTH_SHORT).show(); return }

    val income = hashMapOf<String, Any>(
        "ownerId" to uid,
        "amount" to cleanAmount!!,
        "currency" to currency,
        "category" to selectedCategory,
        "source" to source.trim().take(IncomeValidationLimits.MAX_SOURCE_LENGTH),
        "note" to note.trim().take(IncomeValidationLimits.MAX_NOTE_LENGTH),
        "date" to date,
        "createdAt" to Timestamp.now()
    )

    scope.launch {
        onSavingState(true)
        try {
            FirebaseFirestore.getInstance().collection("users").document(uid).collection("incomes").add(income).await()
            Toast.makeText(context, "Income saved", Toast.LENGTH_SHORT).show()
            delay(200)
            onSaved()
        } catch (e: Exception) {
            Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
            onSavingState(false)
        }
    }
}

/* ============================================================
   TOP BAR
   ============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IncomeTopBar(onBack: () -> Unit) {
    TopAppBar(
        title = { Text("Add Income", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    )
}

/* ============================================================
   AMOUNT INPUT — Premium Huge Input
   ============================================================ */
@Composable
private fun AmountInputSectionIncome(
    amount: String,
    currency: String,
    onAmountChange: (String) -> Unit,
    amountFocusRequester: FocusRequester,
    onNext: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("How much?", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // INCOME THEME: GREEN COLOR
            Text(currency, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold, color = Color(0xFF4CAF50))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = amount,
                onValueChange = onAmountChange,
                textStyle = TextStyle(
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { onNext() }),
                singleLine = true,
                cursorBrush = SolidColor(Color(0xFF4CAF50)),
                modifier = Modifier
                    .width(IntrinsicSize.Min)
                    .defaultMinSize(minWidth = 80.dp)
                    .focusRequester(amountFocusRequester),
                decorationBox = { innerTextField ->
                    if (amount.isEmpty()) {
                        Text("0.00", style = TextStyle(fontSize = 56.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)))
                    }
                    innerTextField()
                }
            )
        }
    }
}

/* ============================================================
   CATEGORY SECTION — Premium Card
   ============================================================ */
@Composable
private fun CategorySectionIncome(categories: List<com.kishan.trackeasy.models.Category>, selectedCategory: String, onCategoryClick: () -> Unit) {
    val category = categories.find { it.name == selectedCategory } ?: categories.firstOrNull()

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onCategoryClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(20.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(54.dp).background(if (category != null) Color(android.graphics.Color.parseColor(category.color)).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.size(16.dp).background(if (category != null) Color(android.graphics.Color.parseColor(category.color)) else Color.Transparent, CircleShape))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(category?.name ?: "Select", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            Icon(Icons.Default.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/* ============================================================
   DETAILS SECTION
   ============================================================ */
@Composable
private fun DetailsSectionIncome(
    date: String, source: String, note: String,
    onDateClick: () -> Unit,
    onSourceChange: (String) -> Unit, onNoteChange: (String) -> Unit,
    sourceFocusRequester: FocusRequester, noteFocusRequester: FocusRequester,
    onNextSource: () -> Unit, onDone: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(20.dp).fillMaxWidth()) {

            // Date Pill
            Surface(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onDateClick),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Outlined.DateRange, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(date, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(16.dp))

            // Source Input
            OutlinedTextField(
                value = source,
                onValueChange = onSourceChange,
                placeholder = { Text("Source (e.g., Client, Company)") },
                leadingIcon = { Icon(Icons.Outlined.Business, null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.fillMaxWidth().focusRequester(sourceFocusRequester),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { onNextSource() })
            )

            Spacer(Modifier.height(12.dp))

            // Note Input
            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                placeholder = { Text("Add note (optional)") },
                leadingIcon = { Icon(Icons.Outlined.EditNote, null, tint = MaterialTheme.colorScheme.primary) },
                supportingText = { Text("${note.length}/${IncomeValidationLimits.MAX_NOTE_LENGTH}", textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth()) },
                minLines = 2, maxLines = 4,
                modifier = Modifier.fillMaxWidth().focusRequester(noteFocusRequester),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() })
            )
        }
    }
}

/* ============================================================
   SAVE BUTTON — Prevents Double Clicks Instantly
   ============================================================ */
@Composable
private fun SaveButtonIncome(isSaving: Boolean, enabled: Boolean, walletColor: Color, onClick: () -> Unit) {
    var localClicked by remember { mutableStateOf(false) }

    LaunchedEffect(isSaving) { if (!isSaving) localClicked = false }

    val actualEnabled = enabled && !localClicked && !isSaving

    Button(
        onClick = {
            if (actualEnabled) {
                localClicked = true
                onClick()
            }
        },
        enabled = actualEnabled,
        colors = ButtonDefaults.buttonColors(containerColor = walletColor, disabledContainerColor = walletColor.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().height(60.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        AnimatedContent(targetState = localClicked || isSaving, label = "SaveButtonState") { saving ->
            if (saving) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Saving Income...", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                }
            } else {
                Text("Save Income", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
            }
        }
    }
}

/* ============================================================
   MODAL BOTTOM SHEET FOR CATEGORY
   ============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryBottomSheetIncome(categories: List<com.kishan.trackeasy.models.Category>, onManageCategories: () -> Unit, selectedCategory: String, onCategorySelected: (String) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Choose Category", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = onManageCategories) {
                    Text("Manage")
                }
            }
            Spacer(Modifier.height(24.dp))

            categories.chunked(4).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { category ->
                        val isSelected = category.name == selectedCategory
                        val parsedColor = Color(android.graphics.Color.parseColor(category.color))
                        Column(
                            modifier = Modifier.weight(1f).clickable { onCategorySelected(category.name) }.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .background(if (isSelected) parsedColor else parsedColor.copy(alpha = 0.15f), RoundedCornerShape(18.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(modifier = Modifier.size(16.dp).background(if (isSelected) Color.White else parsedColor, CircleShape))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(category.name, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(16.dp))
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}