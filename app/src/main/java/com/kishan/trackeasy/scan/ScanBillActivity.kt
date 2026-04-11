package com.kishan.trackeasy.scan

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kishan.trackeasy.data.CategoryRepository
import com.kishan.trackeasy.models.Category
import com.kishan.trackeasy.viewmodel.CategoryViewModel
import com.kishan.trackeasy.viewmodel.CategoryViewModelFactory
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.kishan.trackeasy.data.UserPreferences
import com.kishan.trackeasy.ocr.ReceiptOcrProcessor
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.kishan.trackeasy.BuildConfig
import com.kishan.trackeasy.AdConfig
import android.content.Intent
import android.provider.Settings

class ScanBillActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.LIGHT) }
            val db = FirebaseFirestore.getInstance()
            val uid = FirebaseAuth.getInstance().currentUser?.uid

            LaunchedEffect(uid) {
                if (uid != null) {
                    val doc = db.collection("users").document(uid).get().await()
                    val t = doc.getString("theme") ?: "light"
                    themeMode = when (t ) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }
                }
            }

            TrackEasyTheme(themeMode = themeMode) {
                Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                ) { ScanBillScreen(onBackClick = { finish() }) }
            }
        }
    }
}

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanBillScreen(onBackClick: () -> Unit) {
    val remoteConfig = com.google.firebase.remoteconfig.FirebaseRemoteConfig.getInstance()
    val uid_cat = FirebaseAuth.getInstance().currentUser?.uid ?: return
    var userType_cat by remember { mutableStateOf("normal") }
    LaunchedEffect(uid_cat) {
        FirebaseFirestore.getInstance().collection("users").document(uid_cat).get().addOnSuccessListener { snap ->
            userType_cat = snap.getString("userType") ?: "normal"
        }
    }
    val repository = remember { CategoryRepository() }
    val factory = remember(uid_cat, userType_cat) { CategoryViewModelFactory(repository, uid_cat, userType_cat) }
    val categoryViewModel: CategoryViewModel = viewModel(factory = factory)
    val expenseCategories by categoryViewModel.expenseCategories.collectAsStateWithLifecycle(initialValue = emptyList())

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val db = FirebaseFirestore.getInstance()
    val uid = FirebaseAuth.getInstance().currentUser?.uid

    // User Data & Limits
    var userType by remember { mutableStateOf("normal") }
    var scanCount by remember { mutableIntStateOf(0) }
    var currencySymbol by remember { mutableStateOf("₹") }
    var isLoadingUserData by remember { mutableStateOf(true) }
    var startingBalance by remember { mutableStateOf(0.0) }

    // Local Preferences & Ad Limits
    val userPrefs = remember { UserPreferences(context) }
    var scanCredits by remember { mutableIntStateOf(0) }
    val lastAdWatchDate by userPrefs.lastAdWatchDateFlow.collectAsState(initial = "")

    var rewardedAd: RewardedAd? by remember { mutableStateOf(null) }
    var isAdLoading by remember { mutableStateOf(false) }
    var isAdBlocked by remember { mutableStateOf(false) }
    var showAdPromptDialog by remember { mutableStateOf(false) }
    var showAdBlockDialog by remember { mutableStateOf(false) }
    var showMaxAdsDialog by remember { mutableStateOf(false) }

    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }

    // Check midnight reset for ad limits
    LaunchedEffect(todayStr, lastAdWatchDate) {
        if (lastAdWatchDate.isNotEmpty() && lastAdWatchDate != todayStr) {
            userPrefs.setAdsWatchedToday(0)
            userPrefs.setLastAdWatchDate(todayStr)
        }
    }

    // Load Rewarded Ad Logic
    val loadRewardedAd = {
        isAdLoading = true
        isAdBlocked = false
        coroutineScope.launch {
            var adUnitId = AdConfig.rewardedId
            try {
                remoteConfig.fetchAndActivate().await()
                val remoteId = remoteConfig.getString("rewarded_ad_id")
                if (remoteId.isNotEmpty()) {
                    adUnitId = remoteId
                }
            } catch (e: Exception) {
                Log.e("ScanBill", "Failed to fetch remote config, using fallback", e)
            }
            
            // Assert Prod vs Dev ID Usage
            if (!BuildConfig.DEBUG && adUnitId.contains("3940256099942544")) {
                FirebaseCrashlytics.getInstance().recordException(
                    Exception("Test AdMob ID used in Production Release!")
                )
            }

            val adRequest = AdRequest.Builder().build()
            RewardedAd.load(
                context,
                adUnitId,
                adRequest,
                object : RewardedAdLoadCallback() {
                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        isAdLoading = false
                        rewardedAd = null
                        if (adError.code == AdRequest.ERROR_CODE_NETWORK_ERROR ||
                            adError.code == AdRequest.ERROR_CODE_INTERNAL_ERROR) {
                            isAdBlocked = true
                        }
                        Log.d("ScanBill", "Ad failed to load: ${adError.message}")
                    }
                    override fun onAdLoaded(ad: RewardedAd) {
                        isAdLoading = false
                        isAdBlocked = false
                        rewardedAd = ad
                    }
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        loadRewardedAd()
    }

    // Ad Control States
    var isHandlingAdFlow by remember { mutableStateOf(false) }
    var adsWatchedThisMonth by remember { mutableIntStateOf(0) }

    // OCR States
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var recognizedText by remember { mutableStateOf("") }
    var showResults by remember { mutableStateOf(false) }

    // Form States
    var amount by remember { mutableStateOf("") }
    var date by remember {
        mutableStateOf(SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()))
    }
    var time by remember {
        mutableStateOf(SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()))
    }
    var vendorName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Other") }
    var showCategorySheet by remember { mutableStateOf(false) }

    // Saving State
    var isSaving by remember { mutableStateOf(false) }
    var showFullscreenImage by remember { mutableStateOf(false) }

    // 1. Load User Data & Check Limits
    LaunchedEffect(uid) {
        if (uid != null) {
            try {
                val doc = db.collection("users").document(uid).get().await()
                userType = doc.getString("userType") ?: "normal"
                currencySymbol = doc.getString("currency") ?: "₹"
                startingBalance = doc.getString("startingBalance")?.toDoubleOrNull() ?: 0.0

                val currentMonth = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date())
                val resetMonth = doc.getString("scanResetMonth") ?: ""
                var currentScans = (doc.getLong("scanCount") ?: 0L).toInt()
                
                // Load Ad credits and quotas from Firestore
                scanCredits = (doc.getLong("scanCredits") ?: 0L).toInt()
                adsWatchedThisMonth = (doc.getLong("adsWatchedThisMonth") ?: 0L).toInt()

                if (resetMonth != currentMonth) {
                    val currentDay =
                            java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH)
                    val currentHour =
                            java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

                    if (currentDay > 1 || (currentDay == 1 && currentHour >= 9)) {
                        currentScans = 0
                        db.collection("users")
                                .document(uid)
                                .update(mapOf(
                                    "scanCount" to 0, 
                                    "adsWatchedThisMonth" to 0,
                                    "scanResetMonth" to currentMonth
                                ))
                    }
                }
                scanCount = currentScans

            } catch (e: Exception) {
                Log.e("ScanBill", "Failed to load user data", e)
            } finally {
                isLoadingUserData = false
            }
        }
    }

    // 1.5 Realtime Listener for Instant AdMob Reward Sync from Vercel
    DisposableEffect(uid) {
        if (uid == null) return@DisposableEffect onDispose {}
        
        val listener = db.collection("users").document(uid).addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
            
            scanCredits = (snapshot.getLong("scanCredits") ?: 0L).toInt()
            adsWatchedThisMonth = (snapshot.getLong("adsWatchedThisMonth") ?: 0L).toInt()
            scanCount = (snapshot.getLong("scanCount") ?: 0L).toInt()
        }
        
        onDispose { listener.remove() }
    }

    fun isPrivateDnsEnabled(ctx: android.content.Context): Boolean {
        val mode = Settings.Global.getString(ctx.contentResolver, "private_dns_mode")
        return mode != null && mode != "off"
    }

    val handleScanAttempt = { action: () -> Unit ->
        if (userType.equals("pro", ignoreCase = true) || scanCount < 10) {
            action()
        } else if (scanCredits > 0) {
            action()
        } else {
            val now = System.currentTimeMillis()
            val cooldownRemaining = 5 * 60 * 1000 - (now - (lastAdWatchDate.toLongOrNull() ?: 0L))
            
            if (adsWatchedThisMonth >= 8) {
                showMaxAdsDialog = true
            } else if (cooldownRemaining > 0 && lastAdWatchDate.isNotEmpty()) {
                val sec = cooldownRemaining / 1000
                Toast.makeText(context, "Please wait ${sec/60}m ${sec%60}s before watching another ad.", Toast.LENGTH_SHORT).show()
            } else {
                showAdPromptDialog = true
            }
        }
    }

    val showRewardedAd = {
        if (!isHandlingAdFlow) {
            isHandlingAdFlow = true
            showAdPromptDialog = false

            rewardedAd?.let { ad ->
                val activityContext = context as android.app.Activity
                
                ad.fullScreenContentCallback = object : com.google.android.gms.ads.FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        isHandlingAdFlow = false
                        rewardedAd = null
                        loadRewardedAd()
                    }
                    override fun onAdFailedToShowFullScreenContent(adError: com.google.android.gms.ads.AdError) {
                        isHandlingAdFlow = false
                        rewardedAd = null
                        loadRewardedAd()
                        Toast.makeText(context, "Failed to display ad.", Toast.LENGTH_SHORT).show()
                    }
                }

                if (uid != null) {
                    val options = com.google.android.gms.ads.rewarded.ServerSideVerificationOptions.Builder()
                        .setUserId(uid)
                        .build()
                    ad.setServerSideVerificationOptions(options)
                }

                ad.show(activityContext) { _ ->
                    coroutineScope.launch {
                        userPrefs.setLastAdWatchDate(System.currentTimeMillis().toString())
                        Toast.makeText(context, "Ad finished! Adding credit securely...", Toast.LENGTH_LONG).show()
                        isHandlingAdFlow = false
                    }
                }
            } ?: run {
                isHandlingAdFlow = false
                Toast.makeText(context, "Ad isn't ready. Please wait.", Toast.LENGTH_SHORT).show()
                loadRewardedAd()
            }
        }
    }

    // 2. Camera & Image Launchers
    val galleryLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    selectedImageUri = uri
                    showResults = false
                }
            }

    var tempPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher =
            rememberLauncherForActivityResult(object : ActivityResultContracts.TakePicture() {
                override fun createIntent(context: android.content.Context, input: Uri): Intent {
                    val intent = super.createIntent(context, input)
                    intent.putExtra("android.intent.extras.CAMERA_FACING", 0)
                    intent.putExtra("android.intent.extras.LENS_FACING_FRONT", 0)
                    intent.putExtra("android.intent.extra.USE_FRONT_CAMERA", false)
                    return intent
                }
            }) { success ->
                if (success && tempPhotoUri != null) {
                    selectedImageUri = tempPhotoUri
                    showResults = false
                }
            }
    val permissionLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted
                ->
                if (granted) {
                    val photoFile = File.createTempFile("scan_", ".jpg", context.cacheDir)
                    tempPhotoUri =
                            FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    photoFile
                            )
                    val uriToLaunch = tempPhotoUri
                    if (uriToLaunch != null) {
                        cameraLauncher.launch(uriToLaunch)
                    }
                } else {
                    Toast.makeText(context, "Camera permission required.", Toast.LENGTH_SHORT)
                            .show()
                }
            }

    // New state for advanced OCR fields
    var lineItems by remember { mutableStateOf(emptyList<com.kishan.trackeasy.ocr.LineItem>()) }
    var taxBreakdown by remember { mutableStateOf(emptyList<com.kishan.trackeasy.ocr.TaxBreakdown>()) }
    var paymentMethod by remember { mutableStateOf<com.kishan.trackeasy.ocr.PaymentMethod?>(null) }
    var overallConfidence by remember { mutableStateOf(0f) }
    var detectedCurrency by remember { mutableStateOf<com.kishan.trackeasy.ocr.CurrencyInfo?>(null) }
    var detectedScript by remember { mutableStateOf("latin") }

    // 3. Auto-Trigger OCR when image is selected — uses unified parseReceipt()
    LaunchedEffect(selectedImageUri) {
        val uri = selectedImageUri ?: return@LaunchedEffect
        isProcessing = true
        showResults = false
        try {
            val parsed = ReceiptOcrProcessor.parseReceipt(
                context, uri,
                customCategories = expenseCategories.map { it.name }
            )

            if (parsed.rawText.isNotEmpty()) {
                recognizedText = parsed.rawText

                // Core fields
                if (parsed.amount != null) amount = com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(parsed.amount)
                if (parsed.date != null) date = parsed.date
                if (parsed.time != null) time = parsed.time
                if (parsed.vendor != null) vendorName = parsed.vendor
                category = parsed.category ?: "Other"

                // Advanced fields
                lineItems = parsed.lineItems
                taxBreakdown = parsed.taxBreakdown
                paymentMethod = parsed.paymentMethod
                overallConfidence = parsed.overallConfidence
                detectedCurrency = parsed.currency
                detectedScript = parsed.detectedScript

                showResults = true

                // Show warnings if any
                if (parsed.parsingWarnings.isNotEmpty()) {
                    val warnings = parsed.parsingWarnings.joinToString(", ")
                    Log.d("ScanBill", "OCR Warnings: $warnings")
                }
            } else {
                Toast.makeText(context, "Could not read text clearly.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.e("ScanBill", "OCR Error", e)
            Toast.makeText(context, "OCR Processing failed.", Toast.LENGTH_SHORT).show()
        } finally {
            isProcessing = false
        }
    }

    // 4. Saving logic
    val saveExpense = {
        val cleanAmountStr = amount.replace(",", "")
        if (cleanAmountStr.isBlank() || cleanAmountStr.toDoubleOrNull() == null) {
            Toast.makeText(context, "Please enter a valid amount", Toast.LENGTH_SHORT).show()
        } else if (uid != null) {
            isSaving = true
            coroutineScope.launch {
                try {
                    val firestoreDb = FirebaseFirestore.getInstance()

                    val cleanAmount = cleanAmountStr.toDoubleOrNull() ?: 0.0

                    // Pre-flight check: wallet balance
                    val expenseQuery =
                            firestoreDb
                                    .collection("users")
                                    .document(uid)
                                    .collection("expenses")
                                    .get()
                                    .await()
                    val totalExpenses =
                            expenseQuery.documents.sumOf { it.getDouble("amount") ?: 0.0 }

                    val incomeQuery =
                            firestoreDb
                                    .collection("users")
                                    .document(uid)
                                    .collection("incomes")
                                    .get()
                                    .await()
                    val totalIncomes = incomeQuery.documents.sumOf { it.getDouble("amount") ?: 0.0 }

                    val currentBalance = startingBalance + totalIncomes - totalExpenses

                    if (cleanAmount > currentBalance) {
                        Toast.makeText(
                                        context,
                                        "Insufficient balance. Available: $currencySymbol${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(currentBalance)}",
                                        Toast.LENGTH_LONG
                                )
                                .show()
                        isSaving = false
                        return@launch
                    }

                    var imageUrl = ""
                    val currentUri = selectedImageUri
                    if (currentUri != null) {
                        try {
                            val receiptsDir = java.io.File(context.filesDir, "receipts").apply { mkdirs() }
                            val localFile = java.io.File(receiptsDir, "${System.currentTimeMillis()}.jpg")
                            context.contentResolver.openInputStream(currentUri)?.use { input ->
                                java.io.FileOutputStream(localFile).use { output ->
                                    input.copyTo(output)
                                }
                            }
                            imageUrl = localFile.absolutePath
                        } catch (e: Exception) {
                            Log.e("ScanBill", "Image local save failed", e)
                        }
                    }

                    val expenseData =
                            hashMapOf(
                                    "ownerId" to uid,
                                    "amount" to cleanAmountStr.toDouble(),
                                    "category" to category,
                                    "date" to date,
                                    "time" to time,
                                    "vendor" to vendorName,
                                    "imageUrl" to imageUrl,
                                    "receiptUrl" to imageUrl,
                                    "receiptStoredInCloud" to false,
                                    "note" to "Scanned Receipt - $vendorName",
                                    "createdAt" to com.google.firebase.Timestamp.now(),
                                    "isExpense" to true,
                                    "currency" to currencySymbol,
                                    "source" to "ocr_scan",
                                    "status" to "confirmed"
                            )

                    firestoreDb
                            .collection("users")
                            .document(uid)
                            .collection("expenses")
                            .add(expenseData)
                            .await()

                    // Update scan limit if normal user
                    if (!userType.equals("pro", ignoreCase = true)) {
                        if (scanCount < 10) {
                            firestoreDb
                                    .collection("users")
                                    .document(uid)
                                    .update(
                                            "scanCount",
                                            com.google.firebase.firestore.FieldValue.increment(1)
                                    )
                                    .await()
                        } else if (scanCredits > 0) {
                            // Deduct earned credit atomically and track usage
                            firestoreDb
                                    .collection("users")
                                    .document(uid)
                                    .update(mapOf(
                                            "scanCredits" to com.google.firebase.firestore.FieldValue.increment(-1),
                                            "scanCount" to com.google.firebase.firestore.FieldValue.increment(1)
                                    ))
                                    .await()
                        }
                    }

                    // Log OCR scan history
                    val ocrScanData =
                            hashMapOf(
                                    "timestamp" to com.google.firebase.Timestamp.now(),
                                    "amount" to cleanAmount,
                                    "vendor" to vendorName
                            )

                    firestoreDb
                            .collection("users")
                            .document(uid)
                            .collection("ocr_scans")
                            .add(ocrScanData)
                            .await()

                    Toast.makeText(context, "Expense Saved Successfully!", Toast.LENGTH_SHORT)
                            .show()
                    onBackClick()
                } catch (e: Exception) {
                    Toast.makeText(context, "Failed to save: ${e.message}", Toast.LENGTH_LONG)
                            .show()
                    Log.e("ScanBill", "Error saving", e)
                } finally {
                    isSaving = false
                }
            }
        }
    }

    // UI Rendering
    if (isLoadingUserData) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    // Dialogs
    if (showAdPromptDialog) {
        AlertDialog(
            onDismissRequest = { 
                if (!isHandlingAdFlow) showAdPromptDialog = false 
            },
            title = {
                Text(
                    text = "Unlock Premium Scans",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            text = {
                Column {
                    Text("Out of free OCR scans? Watch a short sponsored video to instantly earn 2 premium scan credits!")
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Monthly Quota: $adsWatchedThisMonth / 8 Ads Watched",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { 
                        if (isPrivateDnsEnabled(context) || isAdBlocked) {
                            showAdPromptDialog = false
                            showAdBlockDialog = true
                            loadRewardedAd()
                        } else {
                            showRewardedAd() 
                        }
                    },
                    enabled = !isHandlingAdFlow,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                         containerColor = MaterialTheme.colorScheme.primary,
                         contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isHandlingAdFlow) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else if (isAdLoading) {
                        Text("Loading Ad...")
                    } else if (rewardedAd == null && !isAdBlocked) {
                        Text("Ad Unavailable")
                    } else {
                        Text("Watch Ad to Earn")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAdPromptDialog = false },
                    enabled = !isHandlingAdFlow
                ) {
                    Text("Maybe Later")
                }
            },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }

    if (showAdBlockDialog) {
        AlertDialog(
            onDismissRequest = { showAdBlockDialog = false },
            title = { Text("Network Issue Detected") },
            text = { Text("We detected a Private DNS, Adblocker, or network issue. Please check your connection or turn off adblockers to watch ads and earn credits.") },
            confirmButton = {
                Button(onClick = { showAdBlockDialog = false }) {
                    Text("Understood")
                }
            }
        )
    }

    if (showMaxAdsDialog) {
        AlertDialog(
            onDismissRequest = { showMaxAdsDialog = false },
            title = { Text("Monthly Limit Reached") },
            text = { Text("You have reached the strict limit of 8 ads for this month. Please wait until the 1st of next month for the limit to reset, or upgrade to Pro for unlimited scans.") },
            confirmButton = {
                Button(onClick = { showMaxAdsDialog = false }) {
                    Text("Got it")
                }
            }
        )
    }

    Scaffold(
            topBar = {
                ScanTopBar(
                        onBackClick = onBackClick,
                        onCreditsClick = { 
                            if (!userType.equals("pro", ignoreCase = true)) {
                                showAdPromptDialog = true 
                            }
                        },
                        scansUsed = if(scanCount < 10) scanCount else 0,
                        maxScans = if(scanCount < 10) 10 else scanCredits,
                        isPro = userType.equals("pro", ignoreCase = true),
                        usingCredits = scanCount >= 10
                )
            },
            contentWindowInsets = WindowInsets(0.dp)
    ) { padding ->
        Column(
                modifier =
                        Modifier.fillMaxSize()
                                .padding(padding)
                                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            ScanReceiptSection(
                    imageUri = selectedImageUri,
                    isProcessing = isProcessing,
                    onCameraClick = {
                        handleScanAttempt {
                            if (ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                val photoFile = File.createTempFile("scan_", ".jpg", context.cacheDir)
                                tempPhotoUri =
                                        FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                photoFile
                                        )
                                val uri = tempPhotoUri
                                if (uri != null) {
                                    cameraLauncher.launch(uri)
                                }
                            } else {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    },
                    onGalleryClick = { 
                        handleScanAttempt {
                            galleryLauncher.launch("image/*") 
                        } 
                    },
                    onImageClick = { showFullscreenImage = true }
            )

            // Fullscreen image viewer dialog
            if (showFullscreenImage && selectedImageUri != null) {
                FullscreenImageViewer(
                    imageUri = selectedImageUri!!,
                    onDismiss = { showFullscreenImage = false }
                )
            }

            // Remove / Retake / Re-select action chips
            if (selectedImageUri != null && !isProcessing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Remove
                    Surface(
                        onClick = {
                            selectedImageUri = null
                            showResults = false
                            amount = ""
                            date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
                            time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                            vendorName = ""
                            category = "Other"
                            recognizedText = ""
                        },
                        modifier = Modifier.weight(1f).height(34.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Close, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text("Remove", fontSize = 11.sp, color = MaterialTheme.colorScheme.error, maxLines = 1)
                        }
                    }

                    // Retake
                    Surface(
                        onClick = {
                            handleScanAttempt {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    val photoFile = File.createTempFile("scan_", ".jpg", context.cacheDir)
                                    tempPhotoUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
                                    val uri = tempPhotoUri
                                    if (uri != null) cameraLauncher.launch(uri)
                                } else {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(34.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CameraAlt, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(4.dp))
                            Text("Retake", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }

                    // Re-select
                    Surface(
                        onClick = {
                            handleScanAttempt { galleryLauncher.launch("image/*") }
                        },
                        modifier = Modifier.weight(1f).height(34.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Image, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(4.dp))
                            Text("Gallery", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }

            AnimatedVisibility(
                    visible = showResults,
                    enter = slideInVertically(initialOffsetY = { 100 }) + fadeIn(),
                    exit = slideOutVertically() + fadeOut()
            ) {
                Column {
                    ScanOcrResultsCard(
                            amount = amount,
                            date = date,
                            time = time,
                            category = category,
                            vendor = vendorName,
                            currency = currencySymbol,
                            onAmountChange = { amount = it },
                            onVendorChange = { vendorName = it },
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
                            onCategoryClick = { showCategorySheet = true },
                            enabled = !isSaving
                    )

                    // Advanced OCR sections
                    Spacer(modifier = Modifier.height(8.dp))
                    ConfidenceIndicator(confidence = overallConfidence)
                    PaymentMethodBadge(paymentMethod = paymentMethod)
                    LineItemsSection(lineItems = lineItems, currencySymbol = currencySymbol)

                    Spacer(modifier = Modifier.height(24.dp))

                    ScanSaveButton(
                            onClick = {
                                focusManager.clearFocus()
                                saveExpense()
                            },
                            isSaving = isSaving,
                            enabled = amount.isNotBlank() && selectedImageUri != null
                    )

                    Spacer(modifier = Modifier.height(48.dp))
                }
            }
        }
    }

    ScanCategoryBottomSheet(
            show = showCategorySheet,
            categories = expenseCategories,
            onDismiss = { showCategorySheet = false },
            onSelect = { selectedCategory ->
                category = selectedCategory
                showCategorySheet = false
            }
    )
}
