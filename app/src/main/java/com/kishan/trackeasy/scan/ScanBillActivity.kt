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
    var showUpgradeScreen by remember { mutableStateOf(false) }
    var startingBalance by remember { mutableStateOf(0.0) }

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

                if (!userType.equals("pro", ignoreCase = true) && scanCount >= 10) {
                    showUpgradeScreen = true
                }
            } catch (e: Exception) {
                Log.e("ScanBill", "Failed to load user data", e)
            } finally {
                isLoadingUserData = false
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
                        firestoreDb
                                .collection("users")
                                .document(uid)
                                .update(
                                        "scanCount",
                                        com.google.firebase.firestore.FieldValue.increment(1)
                                )
                                .await()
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

    if (showUpgradeScreen) {
        ScanProUpgradeScreen(
                onBack = onBackClick,
                onUpgradeClick = {
                    // Navigate to a putative Pro upgrade flow, or just show a message for now
                    Toast.makeText(context, "Pro Upgrade coming soon!", Toast.LENGTH_SHORT).show()
                }
        )
        return
    }

    Scaffold(
            topBar = {
                ScanTopBar(
                        onBackClick = onBackClick,
                        scansUsed = scanCount,
                        maxScans = 10,
                        isPro = userType.equals("pro", ignoreCase = true)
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
                    },
                    onGalleryClick = { galleryLauncher.launch("image/*") }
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
