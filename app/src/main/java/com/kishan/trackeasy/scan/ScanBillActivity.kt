package com.kishan.trackeasy.scan
import com.kishan.trackeasy.expense.expenseCategories

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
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
                    themeMode = if (t == "dark") ThemeMode.DARK else ThemeMode.LIGHT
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
    val scanCredits by userPrefs.scanCreditsFlow.collectAsState(initial = 0)
    val adsWatchedToday by userPrefs.adsWatchedTodayFlow.collectAsState(initial = 0)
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
        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(
            context,
            "ca-app-pub-3940256099942544/5224354917", // Test Ad Unit ID
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    isAdLoading = false
                    rewardedAd = null
                    // Identify DNS / AdBlock Network error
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

    LaunchedEffect(Unit) {
        loadRewardedAd()
    }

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

                if (resetMonth != currentMonth) {
                    val currentDay =
                            java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH)
                    val currentHour =
                            java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

                    // Reset if it's past the 1st of the month OR if it's the 1st AND past 9 AM
                    if (currentDay > 1 || (currentDay == 1 && currentHour >= 9)) {
                        // Reset scans for the new month
                        currentScans = 0
                        db.collection("users")
                                .document(uid)
                                .update(mapOf("scanCount" to 0, "scanResetMonth" to currentMonth))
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

    val handleScanAttempt = { action: () -> Unit ->
        if (userType.equals("pro", ignoreCase = true) || scanCount < 10) {
            action() // Use monthly free scans
        } else if (scanCredits > 0) {
            action() // Use locally earned ad credits
        } else {
            // Out of both free scans and ad credits
            if (adsWatchedToday >= 10) {
                showMaxAdsDialog = true
            } else if (isAdBlocked) {
                showAdBlockDialog = true
                loadRewardedAd()
            } else if (rewardedAd == null && !isAdLoading) {
                loadRewardedAd()
                Toast.makeText(context, "Loading Ad, please try again in a few seconds...", Toast.LENGTH_SHORT).show()
            } else {
                showAdPromptDialog = true
            }
        }
    }

    val showRewardedAd = {
        rewardedAd?.let { ad ->
            val activityContext = context as android.app.Activity
            ad.show(activityContext) { _ ->
                // User earned reward
                coroutineScope.launch {
                    userPrefs.setScanCredits(scanCredits + 2)
                    userPrefs.setAdsWatchedToday(adsWatchedToday + 1)
                    userPrefs.setLastAdWatchDate(todayStr)
                    Toast.makeText(context, "Earned 2 Scan Credits!", Toast.LENGTH_SHORT).show()
                }
            }
            rewardedAd = null
            loadRewardedAd()
        }
        showAdPromptDialog = false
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
            rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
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
                                    "${context.packageName}.provider",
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

    // 3. Auto-Trigger OCR when image is selected
    LaunchedEffect(selectedImageUri) {
        val uri = selectedImageUri ?: return@LaunchedEffect
        isProcessing = true
        showResults = false
        try {
            val elements = ReceiptOcrProcessor.runTextRecognitionWithLayout(context, uri)
            if (elements.isNotEmpty()) {
                val fullText = elements.joinToString("\n") { it.text }
                recognizedText = fullText

                // Extract Amount
                val detectedAmount = ReceiptOcrProcessor.detectBestAmountWithLayout(elements)
                if (detectedAmount != null) amount = detectedAmount.first

                // Extract Date
                val detectedDate = ReceiptOcrProcessor.detectBestDate(elements)
                if (detectedDate != null) date = detectedDate

                // Extract Time
                val detectedTime = ReceiptOcrProcessor.detectBestTime(elements)
                if (detectedTime != null) time = detectedTime

                // Extract Vendor
                val vendor = ReceiptOcrProcessor.detectVendorName(elements)
                if (vendor != null) vendorName = vendor

                // Extract Category
                category = ReceiptOcrProcessor.detectBestCategory(vendor, fullText)

                showResults = true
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
        if (amount.isBlank() || amount.toDoubleOrNull() == null) {
            Toast.makeText(context, "Please enter a valid amount", Toast.LENGTH_SHORT).show()
        } else if (uid != null) {
            isSaving = true
            coroutineScope.launch {
                try {
                    val firestoreDb = FirebaseFirestore.getInstance()
                    val storage = FirebaseStorage.getInstance().reference

                    val cleanAmount = amount.toDoubleOrNull() ?: 0.0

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
                                        "Insufficient balance. Available: $currencySymbol${"%.2f".format(currentBalance)}",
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
                            val ref =
                                    storage.child("receipts/$uid/${System.currentTimeMillis()}.jpg")
                            ref.putFile(currentUri).await()
                            imageUrl = ref.downloadUrl.await().toString()
                        } catch (e: Exception) {
                            Log.e("ScanBill", "Image upload failed", e)
                        }
                    }

                    val expenseData =
                            hashMapOf(
                                    "amount" to amount.toDouble(),
                                    "category" to category,
                                    "date" to date,
                                    "time" to time,
                                    "vendor" to vendorName,
                                    "imageUrl" to imageUrl,
                                    "note" to "Scanned Receipt - $vendorName",
                                    "createdAt" to com.google.firebase.Timestamp.now(),
                                    "isExpense" to true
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
                            // Deduct earned credit instead
                            userPrefs.setScanCredits(scanCredits - 1)
                        }
                    }

                    // Log OCR scan history
                    val ocrScanData =
                            hashMapOf(
                                    "timestamp" to com.google.firebase.Timestamp.now(),
                                    "amount" to (amount.toDoubleOrNull() ?: 0.0),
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
            onDismissRequest = { showAdPromptDialog = false },
            title = { Text("Out of free scans") },
            text = { Text("Watch a short video ad to earn 2 free OCR scan credits.") },
            confirmButton = {
                Button(onClick = { showRewardedAd() }) {
                    Text("Watch Ad")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdPromptDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAdBlockDialog) {
        AlertDialog(
            onDismissRequest = { showAdBlockDialog = false },
            title = { Text("Adblock Detected") },
            text = { Text("We detected a Private DNS or Adblocker. Please turn it off in your device settings to watch ads and earn credits.") },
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
            title = { Text("Daily Limit Reached") },
            text = { Text("You have reached the maximum of 10 ads for today. Please try again tomorrow.") },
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
                                                "${context.packageName}.provider",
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
                    }
            )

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

                    Spacer(modifier = Modifier.height(32.dp))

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
