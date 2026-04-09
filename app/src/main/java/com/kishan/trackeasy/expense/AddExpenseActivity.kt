package com.kishan.trackeasy.expense

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kishan.trackeasy.data.UserPreferences

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.rememberAsyncImagePainter
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.kishan.trackeasy.notifications.DailyNotificationWorker
import com.kishan.trackeasy.notifications.NotificationStateTracker
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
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
object ValidationLimits {
    const val MAX_AMOUNT = 9_999_999.99
    const val MIN_AMOUNT = 0.01
    const val MAX_NOTE_LENGTH = 200
}

/* ============================================================
DATA CLASSES
============================================================ */
// Removed hardcoded categories

/* ============================================================
ACTIVITY
============================================================ */
class AddExpenseActivity : ComponentActivity() {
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

        WindowCompat.setDecorFitsSystemWindows(window, false)
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("AddExpenseActivity", "Could not hide navigation bar: ${e.message}")
        }

        val userPreferences = UserPreferences(this)

        setContent {
            var settingsLoaded by remember { mutableStateOf(false) }
            var userTheme by remember { mutableStateOf("light") }
            var currency by remember { mutableStateOf("₹") }
            var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
            var startingBalance by remember { mutableStateOf(0.0) }
            var userType by remember { mutableStateOf("normal") }

            LaunchedEffect(Unit) {
                try {
                    val settings = userPreferences.getUserSettings()
                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    if (uid != null) {
                        val doc =
                                FirebaseFirestore.getInstance()
                                        .collection("users")
                                        .document(uid)
                                        .get()
                                        .await()
                        if (doc.exists()) {
                            currency =
                                    doc.getString("currency") ?: settings.preferredCurrency ?: "₹"
                            userTheme = doc.getString("theme") ?: "light"
                            userType = doc.getString("userType") ?: "normal"
                            startingBalance =
                                    doc.getString("startingBalance")?.toDoubleOrNull() ?: 0.0
                        } else currency = settings.preferredCurrency ?: "₹"
                    } else currency = settings.preferredCurrency ?: "₹"

                    settings.preferredWalletColor?.let { colorHex ->
                        try {
                            walletColor = Color(colorHex.toColorInt())
                        } catch (_: Exception) {}
                    }
                } catch (_: Exception) {
                    val settings = userPreferences.getUserSettings()
                    currency = settings.preferredCurrency ?: "₹"
                } finally {
                    settingsLoaded = true
                }
            }

            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(uid)
                            .addSnapshotListener { doc, _ ->
                                if (doc != null && doc.exists()) {
                                    userTheme = doc.getString("theme") ?: "light"
                                    currency = doc.getString("currency") ?: currency
                                    userType = doc.getString("userType") ?: "normal"
                                    startingBalance =
                                            doc.getString("startingBalance")?.toDoubleOrNull()
                                                    ?: startingBalance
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
                val categories by viewModel.expenseCategories.collectAsStateWithLifecycle(initialValue = emptyList())

                TrackEasyTheme(themeMode = when (userTheme) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }) {
                    AddExpenseScreen(
                            categories = categories,
                            onManageCategories = {
                                startActivity(Intent(this@AddExpenseActivity, com.kishan.trackeasy.categories.ManageCategoriesActivity::class.java).apply {
                                    putExtra("INITIAL_TAB", "expense")
                                })
                            },
                            currency = currency,
                            walletColor = walletColor,
                            startingBalance = startingBalance,
                            onBack = {
                                finish()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                                } else {
                                    @Suppress("DEPRECATION") overridePendingTransition(0, 0)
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
                                                    @Suppress("DEPRECATION") overridePendingTransition(0, 0)
                                                }
                                            }
                                            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                                                interstitialAd = null
                                                setResult(RESULT_OK)
                                                finish()
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                    overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                                                } else {
                                                    @Suppress("DEPRECATION") overridePendingTransition(0, 0)
                                                }
                                            }
                                        }
                                        interstitialAd?.show(this@AddExpenseActivity)
                                    } else {
                                        setResult(RESULT_OK)
                                        finish()
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                                        } else {
                                            @Suppress("DEPRECATION") overridePendingTransition(0, 0)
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
            WindowInsetsControllerCompat(window, window.decorView)
                    .show(WindowInsetsCompat.Type.navigationBars())
        } catch (_: Exception) {}
    }
}

/* ============================================================
LOADING SCREEN
============================================================ */
@Composable
private fun LoadingScreen(color: Color) {
    Box(
            modifier =
                    Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(WindowInsets.systemBars),
            contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
                modifier = Modifier.size(50.dp),
                color = color,
                strokeWidth = 4.dp
        )
    }
}

/* ============================================================
MAIN ADD EXPENSE SCREEN — REDESIGNED
============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExpenseScreen(
        categories: List<com.kishan.trackeasy.models.Category>,
        onManageCategories: () -> Unit,
        currency: String,
        walletColor: Color,
        startingBalance: Double,
        onBack: () -> Unit,
        onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    val amountFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }

    var amount by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("Food") }
    var note by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var time by rememberSaveable { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<Uri?>(null) }
    var showImagePreview by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val imagePicker =
            rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                receiptUri = uri
            }

    // Staggered Animation State
    var startAnimations by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(100)
        startAnimations = true
        val cal = Calendar.getInstance()
        date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
        time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)

        // Wait for the AnimatedVisibility to compose the TextField before requesting focus
        delay(300)
        try {
            amountFocus.requestFocus() // Auto-focus amount on start
        } catch (e: Exception) {
            Log.w("AddExpense", "Focus skipped: ${e.message}")
        }
    }

    Scaffold(
            topBar = { ExpenseTopBar(onBack) },
            containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Subtle Background Mesh
            AnimatedBackgroundMesh()

            Column(
                    modifier =
                            Modifier.fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // 1. Amount
                AddExpenseAnimatedEntry(visible = startAnimations, delay = 100) {
                    AmountInputSection(
                            amount = amount,
                            currency = currency,
                            onAmountChange = {
                                if (it.isEmpty() || it.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$")))
                                        amount = it
                            },
                            amountFocusRequester = amountFocus,
                            onNext = { noteFocus.requestFocus() }
                    )
                }

                Spacer(Modifier.height(24.dp))

                // 2. Category
                AddExpenseAnimatedEntry(visible = startAnimations, delay = 200) {
                    CategorySection(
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
                AddExpenseAnimatedEntry(visible = startAnimations, delay = 300) {
                    DetailsSection(
                            date = date,
                            time = time,
                            note = note,
                            onDateClick = {
                                val cal = Calendar.getInstance()
                                DatePickerDialog(
                                                context,
                                                { _, y, m, d ->
                                                    cal.set(y, m, d)
                                                    date =
                                                            SimpleDateFormat(
                                                                            "dd MMM yyyy",
                                                                            Locale.getDefault()
                                                                    )
                                                                    .format(cal.time)
                                                },
                                                cal.get(Calendar.YEAR),
                                                cal.get(Calendar.MONTH),
                                                cal.get(Calendar.DAY_OF_MONTH)
                                        )
                                        .show()
                            },
                            onTimeClick = {
                                val cal = Calendar.getInstance()
                                TimePickerDialog(
                                                context,
                                                { _, h, min ->
                                                    cal.set(Calendar.HOUR_OF_DAY, h)
                                                    cal.set(Calendar.MINUTE, min)
                                                    time =
                                                            SimpleDateFormat(
                                                                            "hh:mm a",
                                                                            Locale.getDefault()
                                                                    )
                                                                    .format(cal.time)
                                                },
                                                cal.get(Calendar.HOUR_OF_DAY),
                                                cal.get(Calendar.MINUTE),
                                                false
                                        )
                                        .show()
                            },
                            onNoteChange = {
                                if (it.length <= ValidationLimits.MAX_NOTE_LENGTH) note = it
                            },
                            noteFocusRequester = noteFocus,
                            onDone = {
                                keyboard?.hide()
                                focusManager.clearFocus(true)
                            }
                    )
                }

                Spacer(Modifier.height(16.dp))

                // 4. Receipt
                AddExpenseAnimatedEntry(visible = startAnimations, delay = 400) {
                    ReceiptSection(
                            receiptUri = receiptUri,
                            onAddReceipt = { imagePicker.launch("image/*") },
                            onViewReceipt = { showImagePreview = true },
                            onRemoveReceipt = { receiptUri = null }
                    )
                }

                Spacer(Modifier.height(40.dp))

                // 5. Save Button
                AddExpenseAnimatedEntry(visible = startAnimations, delay = 500) {
                    SaveButton(
                            isSaving = isSaving,
                            enabled = amount.isNotEmpty() && !isSaving,
                            walletColor = walletColor,
                            onClick = {
                                keyboard?.hide()
                                focusManager.clearFocus(true)
                                validateExpense(
                                        context = context,
                                        amount = amount,
                                        note = note,
                                        currency = currency,
                                        selectedCategory = selectedCategory,
                                        date = date,
                                        time = time,
                                        startingBalance = startingBalance,
                                        onInsufficientBalance = {
                                            amount = ""
                                            note = ""
                                            amountFocus.requestFocus()
                                            isSaving = false
                                        },
                                        onDone = { expenseMap ->
                                            saveExpenseToFirestore(
                                                    context = context,
                                                    scope = scope,
                                                    expense = expenseMap,
                                                    receiptUri = receiptUri,
                                                    onSavingState = { isSaving = it },
                                                    onSaved = onSaved
                                            )
                                        }
                                )
                            }
                    )
                }
                Spacer(Modifier.height(40.dp))
            }
        }

        if (showCategoryPicker) {
            CategoryBottomSheet(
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

        if (receiptUri != null && showImagePreview) {
            ImagePreviewDialog(imageUri = receiptUri!!, onDismiss = { showImagePreview = false })
        }
    }
}

/* ============================================================
BACKGROUND ANIMATION
============================================================ */
@Composable
private fun AnimatedBackgroundMesh() {
    val infiniteTransition = rememberInfiniteTransition()
    val alphaAnim by
            infiniteTransition.animateFloat(
                    initialValue = 0.3f,
                    targetValue = 0.6f,
                    animationSpec =
                            infiniteRepeatable(
                                    tween(4000, easing = LinearEasing),
                                    RepeatMode.Reverse
                            )
            )
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
                brush =
                        Brush.radialGradient(
                                listOf(
                                        Color(0xFFFF5252).copy(alpha = 0.1f * alphaAnim),
                                        Color.Transparent
                                )
                        ),
                radius = size.width * 0.8f,
                center = Offset(size.width * 0.5f, size.height * 0.15f)
        )
    }
}

@Composable
private fun AddExpenseAnimatedEntry(visible: Boolean, delay: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
            visible = visible,
            enter =
                    slideInVertically(
                            initialOffsetY = { 60 },
                            animationSpec =
                                    tween(600, delayMillis = delay, easing = FastOutSlowInEasing)
                    ) + fadeIn(animationSpec = tween(600, delayMillis = delay))
    ) { content() }
}

/* ============================================================
VALIDATION + SAVE HELPERS
============================================================ */
private fun validateExpense(
        context: android.content.Context,
        amount: String,
        note: String,
        currency: String,
        selectedCategory: String,
        date: String,
        time: String,
        startingBalance: Double,
        onInsufficientBalance: () -> Unit = {},
        onDone: (HashMap<String, Any>) -> Unit
) {
    val cleanAmount = amount.replace(",", "").toDoubleOrNull()

    when {
        cleanAmount == null -> {
            Toast.makeText(context, "Enter a valid amount", Toast.LENGTH_SHORT).show()
            return
        }
        cleanAmount <= 0 -> {
            Toast.makeText(context, "Amount must be greater than 0", Toast.LENGTH_SHORT).show()
            return
        }
        cleanAmount < ValidationLimits.MIN_AMOUNT -> {
            Toast.makeText(context, "Amount is too small", Toast.LENGTH_SHORT).show()
            return
        }
        cleanAmount > ValidationLimits.MAX_AMOUNT -> {
            Toast.makeText(context, "Amount exceeds limit", Toast.LENGTH_SHORT).show()
            return
        }
        note.length > ValidationLimits.MAX_NOTE_LENGTH -> {
            Toast.makeText(context, "Note is too long", Toast.LENGTH_SHORT).show()
            return
        }
    }

    val uid = FirebaseAuth.getInstance().currentUser?.uid
    if (uid == null) {
        Toast.makeText(context, "Please sign in", Toast.LENGTH_SHORT).show()
        return
    }

    CoroutineScope(Dispatchers.IO).launch {
        try {
            val expenseQuery =
                    FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(uid)
                            .collection("expenses")
                            .get()
                            .await()
            val totalExpenses = expenseQuery.documents.sumOf { it.getDouble("amount") ?: 0.0 }

            val incomeQuery =
                    FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(uid)
                            .collection("incomes")
                            .get()
                            .await()
            val totalIncomes = incomeQuery.documents.sumOf { it.getDouble("amount") ?: 0.0 }

            val currentBalance = startingBalance + totalIncomes - totalExpenses

            if (cleanAmount!! > currentBalance) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                                    context,
                                    "Insufficient balance. Available: $currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(currentBalance)}",
                                    Toast.LENGTH_LONG
                            )
                            .show()
                    onInsufficientBalance()
                }
                return@launch
            }

            val map =
                    hashMapOf<String, Any>(
                            "ownerId" to uid,
                            "amount" to cleanAmount!!,
                            "currency" to currency,
                            "category" to selectedCategory,
                            "note" to note.trim().take(ValidationLimits.MAX_NOTE_LENGTH),
                            "date" to date,
                            "time" to time,
                            "createdAt" to Timestamp.now(),
                            "receiptStoredInCloud" to false
                    )

            withContext(Dispatchers.Main) { onDone(map) }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Balance check failed: ${e.message}", Toast.LENGTH_LONG)
                        .show()
            }
        }
    }
}

private suspend fun saveReceiptLocally(context: android.content.Context, uri: Uri): String? {
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val receiptsDir = java.io.File(context.filesDir, "receipts").apply { mkdirs() }
            val localFile = java.io.File(receiptsDir, "receipt_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                java.io.FileOutputStream(localFile).use { output ->
                    input.copyTo(output)
                }
            }
            localFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}

private fun saveExpenseToFirestore(
        context: android.content.Context,
        scope: CoroutineScope,
        expense: HashMap<String, Any>,
        receiptUri: Uri?,
        onSavingState: (Boolean) -> Unit,
        onSaved: () -> Unit
) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val firestore = FirebaseFirestore.getInstance()

    scope.launch {
        onSavingState(true)
        try {
            if (receiptUri != null) {
                val url = saveReceiptLocally(context, receiptUri)
                if (url != null) {
                    expense["receiptUrl"] = url
                    expense["receiptStoredInCloud"] = false
                }
            }
            firestore.collection("users").document(uid).collection("expenses").add(expense).await()
            NotificationStateTracker.markExpenseLogged(context)
            DailyNotificationWorker.triggerImmediateChecks(context)
            Toast.makeText(context, "Expense saved", Toast.LENGTH_SHORT).show()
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
private fun ExpenseTopBar(onBack: () -> Unit) {
    TopAppBar(
            title = {
                Text(
                        "Add Expense",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    )
}

/* ============================================================
AMOUNT INPUT — Premium Huge Input
============================================================ */
@Composable
private fun AmountInputSection(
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
        Text(
                "How much?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
        ) {
            Text(
                    currency,
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFF5252)
            )
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                    value = amount,
                    onValueChange = onAmountChange,
                    textStyle =
                            TextStyle(
                                    fontSize = 56.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Start
                            ),
                    keyboardOptions =
                            KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                            ),
                    keyboardActions = KeyboardActions(onNext = { onNext() }),
                    singleLine = true,
                    cursorBrush = SolidColor(Color(0xFFFF5252)),
                    modifier =
                            Modifier.width(IntrinsicSize.Min)
                                    .defaultMinSize(minWidth = 80.dp)
                                    .focusRequester(amountFocusRequester),
                    decorationBox = { innerTextField ->
                        if (amount.isEmpty()) {
                            Text(
                                    "0.00",
                                    style =
                                            TextStyle(
                                                    fontSize = 56.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color =
                                                            MaterialTheme.colorScheme.onSurface
                                                                    .copy(alpha = 0.2f)
                                            )
                            )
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
private fun CategorySection(categories: List<com.kishan.trackeasy.models.Category>, selectedCategory: String, onCategoryClick: () -> Unit) {
    val category =
            categories.find { it.name == selectedCategory } ?: categories.firstOrNull()

    Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onCategoryClick),
            shape = RoundedCornerShape(24.dp),
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
                modifier = Modifier.padding(20.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                        modifier =
                                Modifier.size(54.dp)
                                        .background(
                                                if (category != null) Color(android.graphics.Color.parseColor(category.color)).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                                RoundedCornerShape(16.dp)
                                        ),
                        contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.size(16.dp).background(if (category != null) Color(android.graphics.Color.parseColor(category.color)) else Color.Transparent, CircleShape))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                            "Category",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                            category?.name ?: "Select",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                    )
                }
            }
            Icon(
                    Icons.Default.KeyboardArrowDown,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/* ============================================================
DETAILS SECTION
============================================================ */
@Composable
private fun DetailsSection(
        date: String,
        time: String,
        note: String,
        onDateClick: () -> Unit,
        onTimeClick: () -> Unit,
        onNoteChange: (String) -> Unit,
        noteFocusRequester: FocusRequester,
        onDone: () -> Unit
) {
    Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(20.dp).fillMaxWidth()) {
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DateTimerPill(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.DateRange,
                        text = date,
                        onClick = onDateClick
                )
                DateTimerPill(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.Schedule,
                        text = time,
                        onClick = onTimeClick
                )
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    placeholder = { Text("What was this expense for?") },
                    leadingIcon = {
                        Icon(
                                Icons.Outlined.EditNote,
                                null,
                                tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    supportingText = {
                        Text(
                                "${note.length}/${ValidationLimits.MAX_NOTE_LENGTH}",
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth()
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().focusRequester(noteFocusRequester),
                    shape = RoundedCornerShape(16.dp),
                    colors =
                            OutlinedTextFieldDefaults.colors(
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedBorderColor =
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onDone() })
            )
        }
    }
}

@Composable
private fun DateTimerPill(
        modifier: Modifier,
        icon: ImageVector,
        text: String,
        onClick: () -> Unit
) {
    Surface(
            modifier = modifier.clickable(onClick = onClick),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
    ) {
        Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                    icon,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/* ============================================================
RECEIPT SECTION
============================================================ */
@Composable
private fun ReceiptSection(
        receiptUri: Uri?,
        onAddReceipt: () -> Unit,
        onViewReceipt: () -> Unit,
        onRemoveReceipt: () -> Unit
) {
    Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        if (receiptUri == null) {
            Row(
                    modifier =
                            Modifier.fillMaxWidth()
                                    .clickable(onClick = onAddReceipt)
                                    .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                        Icons.Outlined.AddPhotoAlternate,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                            "Attach Receipt",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                    )
                    Text(
                            "Optional proof of purchase",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Card(
                        modifier = Modifier.size(70.dp).clickable(onClick = onViewReceipt),
                        shape = RoundedCornerShape(16.dp)
                ) {
                    Image(
                            painter = rememberAsyncImagePainter(receiptUri),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                            "Receipt attached",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Surface(
                                onClick = onAddReceipt,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                    "Change",
                                    modifier =
                                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                                onClick = onRemoveReceipt,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                    "Remove",
                                    modifier =
                                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ============================================================
SAVE BUTTON — Prevents Double Clicks Instantly
============================================================ */
@Composable
private fun SaveButton(
        isSaving: Boolean,
        enabled: Boolean,
        walletColor: Color,
        onClick: () -> Unit
) {
    var localClicked by remember { mutableStateOf(false) }

    // Reset localClicked if parent resets isSaving (e.g. error occurred)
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
            colors =
                    ButtonDefaults.buttonColors(
                            containerColor = walletColor,
                            disabledContainerColor = walletColor.copy(alpha = 0.5f)
                    ),
            modifier = Modifier.fillMaxWidth().height(60.dp),
            shape = RoundedCornerShape(20.dp)
    ) {
        AnimatedContent(targetState = localClicked || isSaving, label = "SaveButtonState") { saving
            ->
            if (saving) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                            "Saving Expense...",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 16.sp
                    )
                }
            } else {
                Text(
                        "Save Expense",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 18.sp
                )
            }
        }
    }
}

/* ============================================================
MODAL BOTTOM SHEET FOR CATEGORY (Replaces standard Dialog)
============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryBottomSheet(
        categories: List<com.kishan.trackeasy.models.Category>,
        onManageCategories: () -> Unit,
        selectedCategory: String,
        onCategorySelected: (String) -> Unit,
        onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                        "Choose Category",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onManageCategories) {
                    Text("Manage")
                }
            }
            Spacer(Modifier.height(24.dp))

            categories.chunked(4).forEach { row ->
                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    row.forEach { category ->
                        val isSelected = category.name == selectedCategory
                        val parsedColor = Color(android.graphics.Color.parseColor(category.color))
                        Column(
                                modifier =
                                        Modifier.weight(1f)
                                                .clickable { onCategorySelected(category.name) }
                                                .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                    modifier =
                                            Modifier.size(60.dp)
                                                    .background(
                                                            if (isSelected) parsedColor
                                                            else parsedColor.copy(alpha = 0.15f),
                                                            RoundedCornerShape(18.dp)
                                                    ),
                                    contentAlignment = Alignment.Center
                            ) {
                                Box(modifier = Modifier.size(16.dp).background(if (isSelected) Color.White else parsedColor, CircleShape))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                    category.name,
                                    fontSize = 12.sp,
                                    fontWeight =
                                            if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Add invisible spacers if row is not full to maintain alignment
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(16.dp))
            }
            Spacer(Modifier.height(32.dp)) // Padding for bottom nav bar
        }
    }
}

/* ============================================================
IMAGE PREVIEW DIALOG
============================================================ */
@Composable
private fun ImagePreviewDialog(imageUri: Uri, onDismiss: () -> Unit) {
    Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
                modifier = Modifier.fillMaxSize().background(Color.Black),
                contentAlignment = Alignment.Center
        ) {
            Image(
                    painter = rememberAsyncImagePainter(imageUri),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
            )
            IconButton(
                    onClick = onDismiss,
                    modifier =
                            Modifier.align(Alignment.TopEnd)
                                    .padding(20.dp)
                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) { Icon(Icons.Default.Close, null, tint = Color.White) }
        }
    }
}
