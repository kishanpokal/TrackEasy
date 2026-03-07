package com.kishan.trackeasy

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.exifinterface.media.ExifInterface
import coil.compose.rememberAsyncImagePainter
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.kishan.trackeasy.notifications.NotificationStateTracker
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/* ----------------- Expense categories ----------------- */
data class ScanExpenseCategory(val name: String, val icon: ImageVector, val color: Color)

val scanExpenseCategories =
        listOf(
                ScanExpenseCategory("Food", Icons.Default.Restaurant, Color(0xFFFF6B6B)),
                ScanExpenseCategory("Transport", Icons.Default.DirectionsCar, Color(0xFF4ECDC4)),
                ScanExpenseCategory("Shopping", Icons.Default.ShoppingBag, Color(0xFFFFD93D)),
                ScanExpenseCategory("Entertainment", Icons.Default.Movie, Color(0xFFA8E6CF)),
                ScanExpenseCategory(
                        "Bills",
                        Icons.AutoMirrored.Filled.ReceiptLong,
                        Color(0xFF95E1D3)
                ),
                ScanExpenseCategory("Health", Icons.Default.LocalHospital, Color(0xFFFF8B94)),
                ScanExpenseCategory("Education", Icons.Default.School, Color(0xFF6C5CE7)),
                ScanExpenseCategory("Other", Icons.Default.MoreHoriz, Color(0xFFB2B2B2))
        )
/* ----------------- Activity ----------------- */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
class ScanBillActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Make Compose handle window insets and allow hiding nav bars
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Hide system navigation bar for immersive Add/Scan flow (restore on destroy)
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("ScanBillActivity", "Could not hide navigation bar: ${e.message}")
        }
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (e: Exception) {
            Log.w("ScanBill", "FirebaseApp init warning: ${e.message}")
        }
        val userPreferences = UserPreferences(this)
        setContent {
            var settingsLoaded by remember { mutableStateOf(false) }
            var isDark by remember { mutableStateOf(false) }
            var currency by remember { mutableStateOf("₹") }
            var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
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
                            isDark = doc.getString("theme") == "dark"
                            val colorStr = doc.getString("walletColor") ?: "#4CAF50"
                            walletColor =
                                    try {
                                        Color(colorStr.toColorInt())
                                    } catch (_: Exception) {
                                        Color(0xFF4CAF50)
                                    }
                        } else {
                            currency = settings.preferredCurrency ?: "₹"
                        }
                    } else {
                        currency = settings.preferredCurrency ?: "₹"
                    }
                } catch (e: Exception) {
                    Log.e("ScanBill", "Failed to load settings", e)
                } finally {
                    settingsLoaded = true
                }
            }
            // Real-time listener for theme and currency from Firestore
            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(uid)
                            .addSnapshotListener { doc, _ ->
                                if (doc != null && doc.exists()) {
                                    val theme = doc.getString("theme") ?: "light"
                                    isDark = theme == "dark"
                                    currency = doc.getString("currency") ?: currency
                                }
                            }
                }
            }
            if (!settingsLoaded) {
                ScanLoadingScreen()
            } else {
                TrackEasyTheme(themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    ScanBillScreen(
                            currency = currency,
                            walletColor = walletColor,
                            onBack = {
                                finish()
                                exitWithNoTransition()
                            },
                            onSaved = {
                                setResult(RESULT_OK)
                                finish()
                                exitWithNoTransition()
                            }
                    )
                }
            }
        }
    }

    private fun exitWithNoTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else if (Build.VERSION.SDK_INT >= 5) {
            @Suppress("DEPRECATION") overridePendingTransition(0, 0)
        }
        // On API 1-4: No-op (transitions use defaults; negligible impact)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Restore the system navigation bar when leaving this Activity
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("ScanBillActivity", "Could not restore navigation bar: ${e.message}")
        }
    }
}
/* ----------------- Main Screen ----------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanBillScreen(currency: String, walletColor: Color, onBack: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    var scanAmount by rememberSaveable { mutableStateOf("") }
    var scanNote by rememberSaveable { mutableStateOf("") }
    var scanDate by rememberSaveable { mutableStateOf("") }
    var scanTime by rememberSaveable { mutableStateOf("") }
    var scanCategorySelected by rememberSaveable { mutableStateOf(scanExpenseCategories[0].name) }
    var scanReceiptUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var scanReceiptBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scanOcrRunning by remember { mutableStateOf(false) }
    var scanShowConfirmDialog by remember { mutableStateOf(false) }
    var scanOcrResults by remember { mutableStateOf<Map<String, String>?>(null) }
    var scanShowCategoryPicker by remember { mutableStateOf(false) }
    var showImagePreview by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    // Initialize current date/time
    LaunchedEffect(Unit) {
        val cal = Calendar.getInstance()
        scanDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
        scanTime = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
    }
    val tempFile: File = remember { createScanTempFile(context) }
    val cameraUri: Uri = remember {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
    }
    val cameraLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
                if (success) {
                    scanReceiptUri = cameraUri
                    coroutineScope.launch {
                        scanReceiptBitmap = loadBitmapFromUriSafely(context, scanReceiptUri!!)
                        scanShowConfirmDialog = true
                    }
                } else {
                    Toast.makeText(context, "Failed to capture photo", Toast.LENGTH_SHORT).show()
                }
            }
    val galleryLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                uri?.let {
                    scanReceiptUri = it
                    coroutineScope.launch {
                        scanReceiptBitmap = loadBitmapFromUriSafely(context, it)
                        scanShowConfirmDialog = true
                    }
                }
            }
    val cameraPermissionLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted
                ->
                if (granted) cameraLauncher.launch(cameraUri)
                else Toast.makeText(context, "Camera permission denied", Toast.LENGTH_SHORT).show()
            }
    fun handleCameraClick() {
        when {
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED -> cameraLauncher.launch(cameraUri)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    (context as Activity).shouldShowRequestPermissionRationale(
                            Manifest.permission.CAMERA
                    ) -> {
                Toast.makeText(
                                context,
                                "Camera permission is needed to scan receipts",
                                Toast.LENGTH_LONG
                        )
                        .show()
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
            else -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    fun validateAndSave() {
        keyboardController?.hide()
        coroutineScope.launch {
            try {
                isSaving = true
                scanSaveToFirestore(
                        amount = scanAmount,
                        date = scanDate,
                        time = scanTime,
                        note = scanNote,
                        category = scanCategorySelected,
                        uri = scanReceiptUri,
                        context = context,
                        currency = currency
                )
                Toast.makeText(context, "Expense saved successfully", Toast.LENGTH_SHORT).show()
                delay(300)
                onSaved()
            } catch (e: Exception) {
                Log.e("ScanSave", "Failed", e)
                Toast.makeText(context, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isSaving = false
            }
        }
    }
    Scaffold(topBar = { ScanTopBar(onBack = onBack) }) { padding ->
        Column(
                modifier =
                        Modifier.fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(padding)
                                .verticalScroll(rememberScrollState())
        ) {
            // Scan Receipt Section
            ScanReceiptSection(
                    receiptUri = scanReceiptUri,
                    receiptBitmap = scanReceiptBitmap,
                    onCameraClick = { handleCameraClick() },
                    onGalleryClick = { galleryLauncher.launch("image/*") },
                    onViewReceipt = { showImagePreview = true },
                    onRemoveReceipt = {
                        scanReceiptUri = null
                        scanReceiptBitmap = null
                        scanOcrResults = null
                    }
            )
            if (scanOcrRunning) {
                Card(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Processing receipt...", fontWeight = FontWeight.Medium)
                    }
                }
            }
            scanOcrResults?.let { results ->
                ScanOcrResultsCard(
                        results = results,
                        onAccept = {
                            scanAmount = results["amount"] ?: scanAmount
                            scanDate = results["date"] ?: scanDate
                            scanTime = results["time"] ?: scanTime
                            scanNote = results["note"] ?: scanNote
                            results["category"]?.let { scanCategorySelected = it }
                            scanOcrResults = null
                        },
                        onRetry = {
                            scanReceiptBitmap = null
                            scanReceiptUri = null
                            scanOcrResults = null
                        }
                )
            }
            ScanAmountSection(
                    amount = scanAmount,
                    currency = currency,
                    onAmountChange = { newAmount ->
                        if (newAmount.isEmpty() ||
                                        newAmount.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))
                        ) {
                            scanAmount = newAmount
                        }
                    },
                    focusManager = focusManager
            )
            ScanCategorySection(
                    selectedCategory = scanCategorySelected,
                    onCategoryClick = { scanShowCategoryPicker = true }
            )
            ScanDetailsSection(
                    date = scanDate,
                    time = scanTime,
                    note = scanNote,
                    onDateClick = {
                        val cal = Calendar.getInstance()
                        DatePickerDialog(
                                        context,
                                        { _, y, m, d ->
                                            cal.set(y, m, d)
                                            scanDate =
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
                                            scanTime =
                                                    SimpleDateFormat("hh:mm a", Locale.getDefault())
                                                            .format(cal.time)
                                        },
                                        cal.get(Calendar.HOUR_OF_DAY),
                                        cal.get(Calendar.MINUTE),
                                        false
                                )
                                .show()
                    },
                    onNoteChange = { newNote ->
                        if (newNote.length <= 200) {
                            scanNote = newNote
                        }
                    }
            )
            ScanSaveButton(
                    onClick = { validateAndSave() },
                    enabled = scanAmount.isNotEmpty() && !isSaving,
                    walletColor = walletColor
            )
        }
        // Confirm Dialog with OCR
        if (scanShowConfirmDialog && (scanReceiptBitmap != null || scanReceiptUri != null)) {
            ScanConfirmDialog(
                    bitmap = scanReceiptBitmap,
                    uri = scanReceiptUri,
                    onConfirm = {
                        scanShowConfirmDialog = false
                        scanReceiptUri?.let { uri ->
                            scanOcrRunning = true
                            coroutineScope.launch {
                                try {
                                    val elements = runTextRecognitionWithLayout(context, uri)
                                    scanOcrRunning = false
                                    val results = mutableMapOf<String, String>()
                                    detectBestAmountWithLayout(elements)?.let { (amt, _) ->
                                        results["amount"] = amt
                                    }
                                    detectBestDate(elements)?.let { results["date"] = it }
                                    detectBestTime(elements)?.let { results["time"] = it }
                                    detectVendorName(elements)?.let { results["note"] = it }
                                    val fullText = elements.joinToString(" ") { it.text }
                                    detectBestCategory(fullText, elements)?.let {
                                        results["category"] = it
                                    }
                                    if (results["date"].isNullOrBlank()) {
                                        try {
                                            val exifDate = readExifDate(context, uri)
                                            if (!exifDate.isNullOrBlank())
                                                    results["date"] = exifDate
                                        } catch (ex: Exception) {
                                            Log.w("ScanOCR", "EXIF date read failed: ${ex.message}")
                                        }
                                    }
                                    // Final fallback passes: if amount missing, try regex on full
                                    // text
                                    if (results["amount"].isNullOrBlank()) {
                                        detectAmountFromTextFallback(fullText)?.let {
                                            results["amount"] = it
                                        }
                                    }
                                    // If category still missing, default Other
                                    if (results["category"].isNullOrBlank())
                                            results["category"] = "Other"
                                    scanOcrResults = results
                                } catch (e: Exception) {
                                    scanOcrRunning = false
                                    Log.e("ScanOCR", "OCR failed", e)
                                    Toast.makeText(context, "OCR failed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                                ?: Toast.makeText(context, "No image to OCR", Toast.LENGTH_SHORT)
                                        .show()
                    },
                    onCancel = {
                        scanShowConfirmDialog = false
                        scanReceiptBitmap = null
                        scanReceiptUri = null
                    }
            )
        }
        if (scanShowCategoryPicker) {
            ScanCategoryPickerDialog(
                    selectedCategory = scanCategorySelected,
                    onCategorySelected = {
                        scanCategorySelected = it
                        scanShowCategoryPicker = false
                    },
                    onDismiss = { scanShowCategoryPicker = false }
            )
        }
        // Image Preview Dialog
        scanReceiptUri?.let { uri ->
            if (showImagePreview) {
                ScanImagePreviewDialog(imageUri = uri, onDismiss = { showImagePreview = false })
            }
        }
        // Saving Dialog
        if (isSaving) {
            ScanSavingDialog()
        }
    }
}
/* ----------------- UI Components ----------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanTopBar(onBack: () -> Unit) {
    TopAppBar(
            title = {
                Column {
                    Text(
                            "Scan Bill",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            colors =
                    TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                    ),
            modifier = Modifier.shadow(4.dp)
    )
}

@Composable
fun ScanReceiptSection(
        receiptUri: Uri?,
        receiptBitmap: Bitmap?,
        onCameraClick: () -> Unit,
        onGalleryClick: () -> Unit,
        onViewReceipt: () -> Unit,
        onRemoveReceipt: () -> Unit
) {
    Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    )
    ) {
        if (receiptUri == null && receiptBitmap == null) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                        "Scan or Upload Receipt",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                )
                Text(
                        "AI will automatically extract details",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                            modifier = Modifier.weight(1f).clickable(onClick = onCameraClick),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border =
                                    BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                    )
                    ) {
                        Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                    Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                    "Camera",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Surface(
                            modifier = Modifier.weight(1f).clickable(onClick = onGalleryClick),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border =
                                    BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                    )
                    ) {
                        Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                    Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                    "Gallery",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Card(
                        modifier = Modifier.size(80.dp).clickable(onClick = onViewReceipt),
                        shape = RoundedCornerShape(12.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    if (receiptBitmap != null) {
                        Image(
                                bitmap = receiptBitmap.asImageBitmap(),
                                contentDescription = "Receipt",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        receiptUri?.let { uri ->
                            Image(
                                    painter = rememberAsyncImagePainter(uri),
                                    contentDescription = "Receipt",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                            "Receipt attached",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                    )
                    Text(
                            "Tap to preview",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row {
                        TextButton(onClick = onGalleryClick) { Text("Change") }
                        TextButton(
                                onClick = onRemoveReceipt,
                                colors =
                                        ButtonDefaults.textButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                        )
                        ) { Text("Remove") }
                    }
                }
            }
        }
    }
}

@Composable
fun ScanOcrResultsCard(results: Map<String, String>, onAccept: () -> Unit, onRetry: () -> Unit) {
    Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                        "Details Extracted",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (results["amount"] != null) {
                ScanResultRow("Amount", results["amount"]!!)
            }
            if (results["date"] != null) {
                ScanResultRow("Date", results["date"]!!)
            }
            if (results["time"] != null) {
                ScanResultRow("Time", results["time"]!!)
            }
            if (results["note"] != null) {
                ScanResultRow("Vendor", results["note"]!!)
            }
            if (results["category"] != null) {
                ScanResultRow("Category", results["category"]!!)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = onRetry, modifier = Modifier.weight(1f)) {
                    Text("Retry Scan")
                }
                Button(onClick = onAccept, modifier = Modifier.weight(1f)) { Text("Accept") }
            }
        }
    }
}

@Composable
fun ScanResultRow(label: String, value: String) {
    Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanAmountSection(
        amount: String,
        currency: String,
        onAmountChange: (String) -> Unit,
        focusManager: androidx.compose.ui.focus.FocusManager
) {
    Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            colors =
                    CardDefaults.cardColors(containerColor = Color(0xFFFF5252).copy(alpha = 0.08f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                    "Enter Amount",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
            ) {
                Text(
                        currency,
                        style = MaterialTheme.typography.displaySmall,
                        color = Color(0xFFFF5252),
                        fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                        value = amount,
                        onValueChange = onAmountChange,
                        placeholder = {
                            Text(
                                    "0.00",
                                    style = MaterialTheme.typography.displaySmall,
                                    color =
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = 0.5f
                                            )
                            )
                        },
                        textStyle =
                                MaterialTheme.typography.displaySmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                ),
                        keyboardOptions =
                                KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                ),
                        keyboardActions =
                                KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                        singleLine = true,
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent
                                ),
                        modifier = Modifier.width(200.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanCategorySection(selectedCategory: String, onCategoryClick: () -> Unit) {
    val category =
            scanExpenseCategories.find { it.name == selectedCategory } ?: scanExpenseCategories[0]
    Card(
            modifier =
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable {
                        onCategoryClick()
                    },
            shape = RoundedCornerShape(16.dp),
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
    ) {
        Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                        modifier =
                                Modifier.size(48.dp)
                                        .background(
                                                category.color.copy(alpha = 0.15f),
                                                CircleShape
                                        ),
                        contentAlignment = Alignment.Center
                ) {
                    Icon(
                            category.icon,
                            contentDescription = category.name,
                            tint = category.color,
                            modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                            "Category",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                            category.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = "Change category",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanDetailsSection(
        date: String,
        time: String,
        note: String,
        onDateClick: () -> Unit,
        onTimeClick: () -> Unit,
        onNoteChange: (String) -> Unit
) {
    Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                        modifier = Modifier.weight(1f).clickable { onDateClick() },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                                Icons.Outlined.DateRange,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                                if (date.isBlank()) "Select date" else date,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                        )
                    }
                }
                Surface(
                        modifier = Modifier.weight(1f).clickable { onTimeClick() },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                                Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                                if (time.isBlank()) "Select time" else time,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    label = { Text("Add note (optional)") },
                    placeholder = { Text("What was this expense for?") },
                    leadingIcon = {
                        Icon(
                                Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    supportingText = {
                        Text("${note.length}/200", style = MaterialTheme.typography.bodySmall)
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
fun ScanSaveButton(onClick: () -> Unit, enabled: Boolean, walletColor: Color) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by
            animateFloatAsState(
                    targetValue = if (isPressed) 0.95f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "button_scale"
            )
    Button(
            onClick = {
                isPressed = true
                onClick()
                isPressed = false
            },
            enabled = enabled,
            colors =
                    ButtonDefaults.buttonColors(
                            containerColor = walletColor,
                            disabledContainerColor = walletColor.copy(alpha = 0.4f)
                    ),
            modifier = Modifier.fillMaxWidth().padding(20.dp).scale(scale),
            shape = RoundedCornerShape(16.dp)
    ) {
        Text(
                "Save Expense",
                style =
                        MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                        )
        )
    }
}

@Composable
fun ScanLoadingScreen() {
    Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanCategoryPickerDialog(
        selectedCategory: String,
        onCategorySelected: (String) -> Unit,
        onDismiss: () -> Unit
) {
    AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Choose Category", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    scanExpenseCategories.chunked(3).forEach { row ->
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            row.forEach { category ->
                                Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier =
                                                Modifier.clickable {
                                                            onCategorySelected(category.name)
                                                        }
                                                        .padding(8.dp)
                                ) {
                                    Box(
                                            modifier =
                                                    Modifier.size(50.dp)
                                                            .background(
                                                                    category.color.copy(
                                                                            alpha = 0.2f
                                                                    ),
                                                                    CircleShape
                                                            ),
                                            contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                                category.icon,
                                                contentDescription = category.name,
                                                tint = category.color
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                            category.name,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ScanConfirmDialog(bitmap: Bitmap?, uri: Uri?, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Dialog(
            onDismissRequest = onCancel,
            properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
                modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.7f),
                shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Image Preview
                Box(
                        modifier =
                                Modifier.weight(1f)
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (bitmap != null) {
                        Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Receipt Preview",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                        )
                    } else {
                        uri?.let { imageUri ->
                            Image(
                                    painter = rememberAsyncImagePainter(imageUri),
                                    contentDescription = "Receipt Preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
                // Actions
                Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(onClick = onConfirm, modifier = Modifier.weight(1f)) {
                        Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Extract Details")
                    }
                }
            }
        }
    }
}

@Composable
fun ScanImagePreviewDialog(imageUri: Uri, onDismiss: () -> Unit) {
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
                    contentDescription = "Receipt Preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
            )
            IconButton(
                    onClick = onDismiss,
                    modifier =
                            Modifier.align(Alignment.TopEnd)
                                    .padding(16.dp)
                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) { Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White) }
        }
    }
}

@Composable
fun ScanSavingDialog() {
    Dialog(onDismissRequest = {}) {
        Card(shape = RoundedCornerShape(16.dp), elevation = CardDefaults.cardElevation(4.dp)) {
            Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Saving expense...", fontWeight = FontWeight.Medium)
            }
        }
    }
}
/* ----------------- Image Helpers & OCR Pipeline ----------------- */
fun createScanTempFile(context: Context): File {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    val tempFile = File(context.cacheDir, "scan_receipt_$timestamp.jpg")
    if (!tempFile.exists()) tempFile.createNewFile()
    return tempFile
}

suspend fun loadBitmapFromUriSafely(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri).use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                }
                val maxDim = 2400
                val sample = calculateInSampleSize(options, maxDim, maxDim)
                val options2 =
                        BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                var bmp: Bitmap? = null
                context.contentResolver.openInputStream(uri).use { stream ->
                    bmp = BitmapFactory.decodeStream(stream, null, options2)
                }
                bmp?.let {
                    try {
                        context.contentResolver.openInputStream(uri).use { stream ->
                            val exif = ExifInterface(stream!!)
                            val orientation =
                                    exif.getAttributeInt(
                                            ExifInterface.TAG_ORIENTATION,
                                            ExifInterface.ORIENTATION_NORMAL
                                    )
                            val rotate =
                                    when (orientation) {
                                        ExifInterface.ORIENTATION_ROTATE_90 -> 90
                                        ExifInterface.ORIENTATION_ROTATE_180 -> 180
                                        ExifInterface.ORIENTATION_ROTATE_270 -> 270
                                        else -> 0
                                    }
                            if (rotate != 0) {
                                val matrix = Matrix().apply { postRotate(rotate.toFloat()) }
                                val rotated =
                                        Bitmap.createBitmap(
                                                it,
                                                0,
                                                0,
                                                it.width,
                                                it.height,
                                                matrix,
                                                true
                                        )
                                it.recycle()
                                return@withContext rotated
                            }
                        }
                    } catch (ex: Exception) {
                        Log.w("ScanExif", "Rotation failed: ${ex.message}")
                    }
                }
                return@withContext bmp
            } catch (e: Exception) {
                Log.e("ScanBitmapLoad", "Error loading bitmap", e)
                return@withContext null
            }
        }

fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
    val (height: Int, width: Int) = options.outHeight to options.outWidth
    var inSampleSize = 1
    if (height > reqHeight || width > reqWidth) {
        var halfHeight = height / 2
        var halfWidth = width / 2
        while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
            inSampleSize *= 2
        }
    }
    return inSampleSize
}

@SuppressLint("ArrayInDataClass")
data class TextElement(
        val text: String,
        val boundingBox: Rect?,
        val cornerPoints: Array<android.graphics.Point>?,
        val recognizedLanguage: String?,
        val confidence: Float
)
/** Core OCR: preprocess -> ML Kit -> return elements */
suspend fun runTextRecognitionWithLayout(context: Context, uri: Uri): List<TextElement> =
        withContext(Dispatchers.IO) {
            val bmp = loadBitmapFromUriSafely(context, uri) ?: return@withContext emptyList()
            val processed =
                    try {
                        preprocessBitmapForOCR(bmp)
                    } catch (e: Exception) {
                        Log.w("OCR", "Preprocess failed: ${e.message}")
                        bmp
                    }
            val image = InputImage.fromBitmap(processed, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            return@withContext try {
                val result = recognizer.process(image).await()
                val list = mutableListOf<TextElement>()
                for (block in result.textBlocks) {
                    for (line in block.lines) {
                        for (element in line.elements) {
                            list.add(
                                    TextElement(
                                            text = element.text ?: "",
                                            boundingBox = element.boundingBox,
                                            cornerPoints = element.cornerPoints,
                                            recognizedLanguage = element.recognizedLanguage,
                                            confidence = element.confidence ?: 0f
                                    )
                            )
                        }
                    }
                }
                Log.d("OCR_DEBUG", "Found ${list.size} elements")
                list
            } catch (e: Exception) {
                Log.e("OCR", "ML Kit failed: ${e.message}", e)
                emptyList()
            } finally {
                if (processed != bmp) processed.recycle()
                bmp.recycle()
            }
        }
/* ----------------- Preprocessing Helpers ----------------- */
private fun preprocessBitmapForOCR(original: Bitmap): Bitmap {
    var bmp = original
    // gentle resize
    if (bmp.width > 2200) {
        val ratio = 2200f / bmp.width
        val scaled = Bitmap.createScaledBitmap(bmp, 2200, (bmp.height * ratio).toInt(), true)
        if (scaled != bmp) {
            bmp.recycle()
            bmp = scaled
        }
    }
    // grayscale
    val gray = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
    val c = Canvas(gray)
    val paint = Paint()
    val cm = ColorMatrix().apply { setSaturation(0f) }
    paint.colorFilter = ColorMatrixColorFilter(cm)
    c.drawBitmap(bmp, 0f, 0f, paint)
    // slight contrast enhancement
    val enhanced = Bitmap.createBitmap(gray.width, gray.height, Bitmap.Config.ARGB_8888)
    val c2 = Canvas(enhanced)
    val paint2 = Paint()
    val cm2 =
            ColorMatrix(
                    floatArrayOf(
                            1.1f,
                            0f,
                            0f,
                            0f,
                            -10f,
                            0f,
                            1.1f,
                            0f,
                            0f,
                            -10f,
                            0f,
                            0f,
                            1.1f,
                            0f,
                            -10f,
                            0f,
                            0f,
                            0f,
                            1f,
                            0f
                    )
            )
    paint2.colorFilter = ColorMatrixColorFilter(cm2)
    c2.drawBitmap(gray, 0f, 0f, paint2)
    gray.recycle()
    // adaptive threshold
    val thresh = adaptiveThresholdTuned(enhanced)
    enhanced.recycle()
    // deskew
    val deskewed =
            try {
                deskewSimple(thresh)
            } catch (e: Exception) {
                thresh
            }
    if (deskewed != thresh) thresh.recycle()
    return deskewed
}

private fun deskewSimple(src: Bitmap): Bitmap {
    return try {
        val w = src.width
        val h = src.height
        if (w < 200 || h < 200) return src
        val sample = 800
        val ratio = sample.toFloat() / w
        val small = Bitmap.createScaledBitmap(src, sample, (h * ratio).toInt(), true)
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        val rowSums = IntArray(small.height)
        for (y in 0 until small.height) {
            var row = 0
            for (x in 0 until small.width) {
                val p = pixels[y * small.width + x]
                val gray = p and 0xFF
                if (gray < 200) row++
            }
            rowSums[y] = row
        }
        var top = 0
        var bottom = small.height - 1
        for (i in 0 until small.height) {
            if (rowSums[i] > small.width * 0.02) {
                top = i
                break
            }
        }
        for (i in small.height - 1 downTo 0) {
            if (rowSums[i] > small.width * 0.02) {
                bottom = i
                break
            }
        }
        fun leftMostInRow(y: Int): Int {
            for (x in 0 until small.width) {
                val p = pixels[y * small.width + x]
                val gray = p and 0xFF
                if (gray < 200) return x
            }
            return -1
        }
        val midTop = (top + minOf(top + 10, small.height - 1)) / 2
        val midBottom = (maxOf(bottom - 10, 0) + bottom) / 2
        val leftTop = leftMostInRow(midTop)
        val leftBottom = leftMostInRow(midBottom)
        small.recycle()
        if (leftTop >= 0 && leftBottom >= 0 && leftTop != leftBottom) {
            val dy = (midBottom - midTop).toDouble()
            val dx = (leftBottom - leftTop).toDouble()
            val angle = kotlin.math.atan2(dx, dy) * 180 / Math.PI
            if (kotlin.math.abs(angle) in 0.6..8.0) {
                val matrix = Matrix().apply { postRotate(angle.toFloat()) }
                val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
                if (rotated.width > 0) {
                    src.recycle()
                    return rotated
                }
            }
        }
        src
    } catch (e: Exception) {
        Log.w("Deskew", "failed: ${e.message}")
        src
    }
}

private fun adaptiveThresholdTuned(bitmap: Bitmap): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val block =
            when {
                w > 2000 -> 35
                w > 1200 -> 21
                else -> 15
            }
    val c = if (w > 2000) 8 else 6
    val half = block / 2
    val scratch = IntArray(block * block)
    for (y in 0 until h) {
        for (x in 0 until w) {
            var sum = 0
            var cnt = 0
            var idx = 0
            for (dy in -half..half) {
                val ny = (y + dy).coerceIn(0, h - 1)
                for (dx in -half..half) {
                    val nx = (x + dx).coerceIn(0, w - 1)
                    val v = pixels[ny * w + nx] and 0xFF
                    scratch[idx++] = v
                    sum += v
                    cnt++
                }
            }
            val avg = sum / cnt
            val cur = pixels[y * w + x] and 0xFF
            val pixel = if (cur > avg - c) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
            out.setPixel(x, y, pixel)
        }
    }
    return out
}
/* ----------------- Layout-aware helpers ----------------- */
private fun getNearbyElements(
        center: TextElement,
        all: List<TextElement>,
        radiusPx: Int
): List<TextElement> {
    val cbox = center.boundingBox ?: return emptyList()
    val cx = cbox.centerX()
    val cy = cbox.centerY()
    return all.filter { e ->
        val b = e.boundingBox ?: return@filter false
        kotlin.math.abs(b.centerX() - cx) <= radiusPx &&
                kotlin.math.abs(b.centerY() - cy) <= radiusPx &&
                e != center
    }
}

private fun distance(a: TextElement, b: TextElement): Double {
    val ba = a.boundingBox ?: return Double.MAX_VALUE
    val bb = b.boundingBox ?: return Double.MAX_VALUE
    val dx = (ba.centerX() - bb.centerX()).toDouble()
    val dy = (ba.centerY() - bb.centerY()).toDouble()
    return sqrt(dx * dx + dy * dy)
}
// Find value adjacent to label (right or below, common in receipts)
private fun findAdjacentValue(
        labelEl: TextElement,
        elements: List<TextElement>,
        isDate: Boolean = false
): String? {
    val candidates = getNearbyElements(labelEl, elements, 200)
    val sortedByRight = candidates.sortedBy { it.boundingBox?.left ?: Int.MAX_VALUE }
    val sortedByBelow = candidates.sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }
    // Prefer right-adjacent (label-value pairs)
    val rightCand =
            sortedByRight.firstOrNull {
                val box = it.boundingBox
                box?.let { b ->
                    b.top > labelEl.boundingBox!!.top - 50 &&
                            b.bottom < labelEl.boundingBox!!.bottom + 50 &&
                            b.left > labelEl.boundingBox!!.right + 10
                } == true
            }
    if (rightCand != null) {
        val parsed = if (isDate) tryParseToStandardDate(rightCand.text) else rightCand.text
        if (parsed != null) return parsed
    }
    // Fallback to below
    val belowCand =
            sortedByBelow.firstOrNull {
                val box = it.boundingBox
                box?.let { b ->
                    b.left > labelEl.boundingBox!!.left - 50 &&
                            b.right < labelEl.boundingBox!!.right + 50 &&
                            b.top > labelEl.boundingBox!!.bottom + 10
                } == true
            }
    if (belowCand != null) {
        val parsed = if (isDate) tryParseToStandardDate(belowCand.text) else belowCand.text
        if (parsed != null) return parsed
    }
    return null
}
/* ----------------- Amount detection ----------------- */
fun detectBestAmountWithLayout(elements: List<TextElement>): Pair<String, Double>? {
    if (elements.isEmpty()) return null
    // ---------------- KEYWORDS ----------------
    val FINAL_TOTAL_KEYWORDS =
            listOf(
                    "total",
                    "grand total",
                    "net payable",
                    "amount due",
                    "amount payable",
                    "balance due",
                    "to pay",
                    "paid amount"
            )
    val REJECT_KEYWORDS =
            listOf(
                    "qty",
                    "quantity",
                    "gst",
                    "cgst",
                    "sgst",
                    "igst",
                    "tax",
                    "discount",
                    "invoice",
                    "bill no",
                    "order no",
                    "rate",
                    "price",
                    "each"
            )
    // ---------------- IMAGE POSITION ----------------
    val maxBottom = elements.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: return null
    val bottomZone = maxBottom * 0.65 // bottom 35%
    // ---------------- AMOUNT REGEX ----------------
    val amountRegex =
            Regex(
                    """(?:₹|rs\.?|inr|\$|€|£)?\s*([0-9]{1,3}(?:[, ][0-9]{3})*(?:\.[0-9]{2})?)""",
                    RegexOption.IGNORE_CASE
            )
    data class Candidate(val value: Double, val score: Double, val text: String)
    val candidates = mutableListOf<Candidate>()
    // ---------------- SCAN ELEMENTS ----------------
    for (el in elements) {
        val text = el.text.lowercase()
        val box = el.boundingBox ?: continue
        // ---- HARD FILTERS (MOST IMPORTANT) ----
        if (REJECT_KEYWORDS.any { text.contains(it) }) continue
        if (text.count { it.isDigit() } <= 2) continue // quantities / invoice ids
        val match = amountRegex.find(el.text) ?: continue
        val raw = match.groupValues[1].replace(",", "")
        val value = raw.toDoubleOrNull() ?: continue
        // ---- SANITY RANGE ----
        if (value < 1.0 || value > 10_000_000) continue
        var score = 0.0
        // ---- CONFIDENCE ----
        score += el.confidence * 200
        // ---- BOTTOM PRIORITY ----
        if (box.bottom >= bottomZone) {
            score += 500
        } else {
            score -= 300 // punish mid-table prices
        }
        // ---- SIZE EMPHASIS ----
        score += box.height() * 2
        // ---- KEYWORD BOOST ----
        FINAL_TOTAL_KEYWORDS.forEach { if (text.contains(it)) score += 700 }
        // ---- DECIMAL PREFERENCE ----
        if (raw.contains(".")) score += 120
        candidates.add(Candidate(value = value, score = score, text = el.text))
    }
    if (candidates.isEmpty()) return null
    // ---------------- FINAL SELECTION ----------------
    // Highest score wins
    // If tie → larger value wins (final total usually highest)
    val best =
            candidates.maxWithOrNull(compareBy<Candidate> { it.score }.thenBy { it.value })
                    ?: return null
    val formatted = String.format(Locale.getDefault(), "%.2f", best.value)
    return Pair(formatted, best.score)
}
/* ----------------- Fallback heuristic ----------------- */
fun detectAmountFromTextFallback(fullText: String): String? {
    val regex =
            Regex(
                    """(?:₹|rs\.?|inr|\$|€|£)?\s*([0-9]{1,3}(?:[, ][0-9]{3})*(?:\.[0-9]{2})?)""",
                    RegexOption.IGNORE_CASE
            )
    val values =
            regex.findAll(fullText)
                    .map { it.groupValues[1].replace(",", "") }
                    .mapNotNull { it.toDoubleOrNull() }
                    .filter { it in 1.0..10000000.0 }
                    .toList()
    if (values.isEmpty()) return null
    val last = values.last()
    return String.format(Locale.getDefault(), "%.2f", last)
}
/* ----------------- Date detection ----------------- */
fun detectBestDate(elements: List<TextElement>): String? {
    val dateKeywords =
            listOf(
                    "date",
                    "dated",
                    "invoice date",
                    "bill date",
                    "transaction date",
                    "issue date",
                    "valid from",
                    "receipt date"
            )
    val datePatterns =
            listOf(
                    Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b"""),
                    Regex("""\b\d{4}[/-]\d{1,2}[/-]\d{1,2}\b"""),
                    Regex(
                            """\b\d{1,2}\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{2,4}\b""",
                            RegexOption.IGNORE_CASE
                    ),
                    Regex("""\b\d{1,2}\.\d{1,2}\.\d{2,4}\b"""),
                    Regex("""\b\d{2,4}[-/]\d{1,2}[-/]\d{1,2}\b"""),
                    Regex(
                            """\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(st|nd|rd|th)?\s*,\s*\d{2,4}\b""",
                            RegexOption.IGNORE_CASE
                    )
            )
    // Prioritize label-value pairs
    for (el in elements) {
        val textLower = el.text.lowercase()
        if (dateKeywords.any { textLower.contains(it) }) {
            val adjacent = findAdjacentValue(el, elements, isDate = true)
            if (adjacent != null && isReasonableDate(adjacent)) {
                Log.d("DateDetect", "Found via label: $adjacent")
                return adjacent
            }
        }
    }
    // Fallback: Scan all elements, prioritize top/header (top 40%)
    val maxTop = elements.mapNotNull { it.boundingBox?.top }.maxOrNull() ?: return null
    val topZone = maxTop * 0.4
    val topElements = elements.filter { (it.boundingBox?.top ?: Int.MAX_VALUE) <= topZone }
    for (el in topElements + elements) {
        if (el.confidence < 0.5f) continue
        for (pattern in datePatterns) {
            val match = pattern.find(el.text) ?: continue
            val parsed = tryParseToStandardDate(match.value)
            if (parsed != null && isReasonableDate(parsed)) {
                Log.d("DateDetect", "Found via pattern: $parsed")
                return parsed
            }
        }
    }
    // Ultimate fallback: 8-digit patterns
    val fullText = elements.joinToString(" ") { it.text }
    val eightDigit = Regex("""\b\d{8}\b""").find(fullText)
    eightDigit?.let { parseEightDigitDate(it.value) }?.let {
        return it
    }
    return null
}
/* ----------------- Time detection ----------------- */
fun detectBestTime(elements: List<TextElement>): String? {
    val timeKeywords = listOf("time", "issued", "time:", "at:", "pm", "am")
    val timePatterns =
            listOf(
                    Regex(
                            """\b\d{1,2}:\d{2}\s*(AM|PM|a\.m\.|p\.m\.)?\b""",
                            RegexOption.IGNORE_CASE
                    ),
                    Regex("""\b\d{1,2}\.\d{2}\s*(AM|PM)?\b""", RegexOption.IGNORE_CASE),
                    Regex("""\b\d{1,2}\s*(h|hr)\s*\d{2}\b""", RegexOption.IGNORE_CASE),
                    Regex("""\b(2[0-3]|[01]?\d):([0-5]?\d)\b"""),
                    Regex("""\b\d{1,2}\s*(am|pm)\b""", RegexOption.IGNORE_CASE)
            )
    // Associate with dates or labels
    val dateElements =
            elements.filter { el ->
                val text = el.text.lowercase()
                timeKeywords.any { text.contains(it) } || tryParseToStandardDate(el.text) != null
            }
    for (dateEl in dateElements) {
        val nearbyTimes =
                getNearbyElements(dateEl, elements, 150).filter { el -> el.confidence > 0.6f }
        for (nearTime in nearbyTimes) {
            for (pattern in timePatterns) {
                val match = pattern.find(nearTime.text) ?: continue
                val parsed = tryParseToStandardTime(match.value)
                if (parsed != null) {
                    Log.d("TimeDetect", "Found near date/label: $parsed")
                    return parsed
                }
            }
        }
    }
    // Fallback: Direct scan
    for (el in elements) {
        if (el.confidence < 0.4f) continue
        for (pattern in timePatterns) {
            val match = pattern.find(el.text) ?: continue
            val parsed = tryParseToStandardTime(match.value)
            if (parsed != null) return parsed
        }
    }
    return null
}
/* ----------------- Vendor detection ----------------- */
fun detectVendorName(elements: List<TextElement>): String? {
    val rejectWords = listOf("invoice", "receipt", "tax", "gst", "bill", "cash", "total")
    val topCandidates =
            elements
                    .filter {
                        it.confidence >= 0.55f &&
                                it.boundingBox != null &&
                                it.boundingBox!!.top < 600 &&
                                it.text.length >= 3 &&
                                rejectWords.none { r -> it.text.lowercase().contains(r) }
                    }
                    .sortedBy { it.boundingBox!!.top }
    if (topCandidates.isEmpty()) return null
    val first = topCandidates.first().text.trim()
    val second = topCandidates.getOrNull(1)?.text?.trim()
    // Merge two lines if visually close
    return if (second != null &&
                    topCandidates[1].boundingBox!!.top < topCandidates[0].boundingBox!!.bottom + 60
    ) {
        "$first $second".take(100)
    } else {
        first.take(100)
    }
}
/* ----------------- Category detection ----------------- */
fun detectBestCategory(fullText: String, elements: List<TextElement>): String {
    val textLower = fullText.lowercase()
    val categoryMap =
            mapOf(
                    "Food" to
                            listOf(
                                    "restaurant",
                                    "cafe",
                                    "pizza",
                                    "burger",
                                    "biryani",
                                    "hotel",
                                    "dhaba",
                                    "zomato",
                                    "swiggy",
                                    "mcdonalds",
                                    "kfc",
                                    "dominos",
                                    "subway",
                                    "starbucks",
                                    "dunkin",
                                    "food",
                                    "meal",
                                    "dining",
                                    "grocery",
                                    "supermarket"
                            ),
                    "Transport" to
                            listOf(
                                    "uber",
                                    "ola",
                                    "taxi",
                                    "bus",
                                    "metro",
                                    "fuel",
                                    "petrol",
                                    "diesel",
                                    "fastag",
                                    "cab",
                                    "auto",
                                    "train",
                                    "flight",
                                    "parking",
                                    "toll",
                                    "transport",
                                    "ride"
                            ),
                    "Shopping" to
                            listOf(
                                    "amazon",
                                    "flipkart",
                                    "mall",
                                    "store",
                                    "shopping",
                                    "dmart",
                                    "reliance",
                                    "walmart",
                                    "target",
                                    "bigbazaar",
                                    "clothing",
                                    "electronics",
                                    "groceries",
                                    "retail"
                            ),
                    "Entertainment" to
                            listOf(
                                    "movie",
                                    "cinema",
                                    "pvr",
                                    "inox",
                                    "netflix",
                                    "spotify",
                                    "ticket",
                                    "concert",
                                    "theatre",
                                    "gaming",
                                    "books",
                                    "entertainment"
                            ),
                    "Bills" to
                            listOf(
                                    "electricity",
                                    "water",
                                    "recharge",
                                    "internet",
                                    "bill",
                                    "utility",
                                    "phone",
                                    "mobile",
                                    "broadband",
                                    "gas",
                                    "rent",
                                    "subscription"
                            ),
                    "Health" to
                            listOf(
                                    "hospital",
                                    "clinic",
                                    "pharmacy",
                                    "medicine",
                                    "doctor",
                                    "medical",
                                    "healthcare",
                                    "insurance",
                                    "gym",
                                    "fitness"
                            ),
                    "Education" to
                            listOf(
                                    "school",
                                    "college",
                                    "fees",
                                    "course",
                                    "tuition",
                                    "books",
                                    "stationery",
                                    "online course",
                                    "education"
                            )
            )
    var best = "Other"
    var maxScore = 0.0
    // Boost if keyword near vendor/amount (contextual)
    val vendorEl = elements.firstOrNull { detectVendorName(listOf(it)) != null }
    val amountEl = elements.firstOrNull { detectBestAmountWithLayout(listOf(it)) != null }
    val contextElements =
            (vendorEl?.let { getNearbyElements(it, elements, 100) }
                    ?: emptyList()) +
                    (amountEl?.let { getNearbyElements(it, elements, 100) } ?: emptyList())
    for ((cat, keywords) in categoryMap) {
        var score = 0.0
        for (kw in keywords) {
            if (textLower.contains(kw)) score += 10.0
            // Proximity boost: +20 if in context
            if (contextElements.any { it.text.lowercase().contains(kw) }) score += 20.0
        }
        if (score > maxScore) {
            maxScore = score
            best = cat
        }
    }
    Log.d("CategoryDetect", "Best: $best (score: $maxScore)")
    return best
}
/* ----------------- Date/time parsing helpers ----------------- */
fun tryParseToStandardDate(raw: String): String? {
    val cleaned = raw.replace(Regex("[,]"), " ").trim()
    val formats =
            listOf(
                    "dd/MM/yyyy",
                    "d/M/yyyy",
                    "dd-MM-yyyy",
                    "d-M-yyyy",
                    "dd MMM yyyy",
                    "d MMM yyyy",
                    "yyyy-MM-dd",
                    "yyyy/MM/dd",
                    "dd MMMM yyyy",
                    "dd.MM.yyyy",
                    "d.M.yyyy",
                    "MM/dd/yyyy",
                    "M/d/yyyy",
                    "MMM dd, yyyy",
                    "MMMM dd, yyyy",
                    "dd/MM/yy",
                    "d/M/yy",
                    "dd-MM-yy",
                    "yyyy:MM:dd HH:mm:ss",
                    "yyyyMMdd",
                    "ddMMyyyy",
                    "ddMMyy",
                    "dd.MM.yy",
                    "dd/MM",
                    "MM/yyyy",
                    "MMM yy",
                    "dd-MMM-yy",
                    "EEE, dd MMM yyyy",
                    "MM/dd/yy",
                    "d/M/yy",
                    "dd-MMM-yyyy",
                    "MMM d, yyyy",
                    "dd/MM/YY",
                    "DD-MM-YYYY",
                    "d.m.y",
                    "MMM d yy",
                    "ddth MMM yyyy"
            )
    for (fmt in formats) {
        try {
            val sdf = SimpleDateFormat(fmt, Locale.ENGLISH)
            sdf.isLenient = false
            val dt = sdf.parse(cleaned) ?: continue
            return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(dt)
        } catch (_: Exception) {}
    }
    return null
}

fun tryParseToStandardTime(raw: String): String? {
    val normalized =
            raw.replace(".", ":").replace("h", ":").trim().replace(Regex("(?i)(am|pm)$")) {
                " ${it.value}"
            }
    val formats =
            listOf(
                    "hh:mm a",
                    "h:mm a",
                    "HH:mm",
                    "H:mm",
                    "hh:mma",
                    "h:mma",
                    "HHmm",
                    "hmm",
                    "HH:mm:ss",
                    "hh:mm:ss a",
                    "h:mm",
                    "HH:mm a",
                    "hh mm",
                    "H mm a"
            )
    for (fmt in formats) {
        try {
            val sdf = SimpleDateFormat(fmt, Locale.ENGLISH)
            sdf.isLenient = true
            val dt = sdf.parse(normalized) ?: continue
            return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(dt)
        } catch (_: Exception) {}
    }
    return null
}

fun isReasonableDate(dateStr: String): Boolean {
    try {
        val format = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val date = format.parse(dateStr) ?: return false
        val calNow = Calendar.getInstance()
        val twoYearsAgo =
                Calendar.getInstance()
                        .apply {
                            time = calNow.time
                            add(Calendar.YEAR, -2)
                        }
                        .time
        val oneMonthFuture =
                Calendar.getInstance()
                        .apply {
                            time = calNow.time
                            add(Calendar.MONTH, 1)
                        }
                        .time
        return date.after(twoYearsAgo) && date.before(oneMonthFuture)
    } catch (e: Exception) {
        return false
    }
}

fun parseEightDigitDate(raw: String): String? {
    if (raw.length != 8) return null
    // try YYYYMMDD
    try {
        val y = raw.substring(0, 4).toInt()
        val m = raw.substring(4, 6).toInt()
        val d = raw.substring(6, 8).toInt()
        val cal = Calendar.getInstance().apply { set(y, m - 1, d) }
        if (isValidCalendarDate(cal))
                return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
    } catch (_: Exception) {}
    // try DDMMYYYY
    try {
        val d = raw.substring(0, 2).toInt()
        val m = raw.substring(2, 4).toInt()
        val y = raw.substring(4, 8).toInt()
        val cal = Calendar.getInstance().apply { set(y, m - 1, d) }
        if (isValidCalendarDate(cal))
                return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
    } catch (_: Exception) {}
    return null
}

private fun isValidCalendarDate(cal: Calendar): Boolean {
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val max = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    return day in 1..max && cal.get(Calendar.MONTH) in 0..11
}
/* ----------------- EXIF / Upload / Save ----------------- */
fun readExifDate(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.openInputStream(uri).use { stream ->
            if (stream == null) return null
            val exif = ExifInterface(stream)
            val tag =
                    exif.getAttribute(ExifInterface.TAG_DATETIME)
                            ?: exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
            if (tag != null) {
                val sdf = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.getDefault())
                try {
                    val dt = sdf.parse(tag)
                    if (dt != null) SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(dt)
                    else null
                } catch (_: Exception) {
                    tryParseToStandardDate(tag.replace(":", "-"))
                }
            } else null
        }
    } catch (e: Exception) {
        Log.w("ScanExif", "Failed readExifDate: ${e.message}")
        null
    }
}

suspend fun uploadToFirebaseWithRetries(
        context: Context,
        imageUri: Uri,
        uid: String,
        folder: String = "users"
): String {
    return withContext(Dispatchers.IO) {
        val storage = FirebaseStorage.getInstance()
        val firebaseBucket =
                try {
                    FirebaseApp.getInstance().options.storageBucket ?: "UNKNOWN_BUCKET"
                } catch (_: Exception) {
                    "UNKNOWN_BUCKET"
                }
        try {
            context.contentResolver.openInputStream(imageUri)?.close()
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.GINGERBREAD) {
                throw IOException("Cannot open image Uri: ${e.message}", e)
            } else {
                @Suppress("DEPRECATION") throw IOException("Cannot open image Uri: ${e.message}")
            }
        }
        val baseName = "${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}.jpg"
        val path = "$folder/$uid/receipts/$baseName"
        val ref = storage.reference.child(path)
        suspend fun doPutFile(): String {
            ref.putFile(imageUri).await()
            return ref.downloadUrl.await().toString()
        }
        suspend fun doPutBytes(): String {
            val bytes = context.contentResolver.openInputStream(imageUri).use { it!!.readBytes() }
            ref.putBytes(bytes).await()
            return ref.downloadUrl.await().toString()
        }
        try {
            return@withContext doPutFile()
        } catch (ex: Exception) {
            Log.w("ScanSave", "putFile failed: ${ex.message}", ex)
            val msg = ex.message ?: ""
            val is404ish =
                    (ex is StorageException &&
                            (msg.contains("Not Found", true) ||
                                    msg.contains("Object does not exist", true))) ||
                            msg.contains("terminated the upload session", true)
            if (!is404ish) {
                try {
                    return@withContext doPutBytes()
                } catch (e2: Exception) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.GINGERBREAD) {
                        val detail =
                                "Upload failed non-404; bucket=$firebaseBucket path=/$path; errors: ${ex.message} / ${e2.message}"
                        throw IOException(detail, e2)
                    } else {
                        @Suppress("DEPRECATION")
                        val detail =
                                IOException(
                                        "Upload failed non-404; bucket=$firebaseBucket path=/$path; errors: ${ex.message} / ${e2.message}"
                                )
                        throw detail
                    }
                }
            } else {
                try {
                    return@withContext doPutBytes()
                } catch (e2: Exception) {
                    Log.w("ScanSave", "putBytes after 404 failed: ${e2.message}", e2)
                    val retryName =
                            "${System.currentTimeMillis()}_${Random.nextInt(10000, 99999)}.jpg"
                    val retryPath = "$folder/$uid/receipts/$retryName"
                    try {
                        val retryRef = storage.reference.child(retryPath)
                        retryRef.putFile(imageUri).await()
                        return@withContext retryRef.downloadUrl.await().toString()
                    } catch (retryEx: Exception) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.GINGERBREAD) {
                            val detail =
                                    """Upload failed after retries. bucket=$firebaseBucket tried: /$path and retry with new filename errors: original=${ex.message}, putBytes=${e2.message}, retry=${retryEx.message}""".trimIndent()
                            throw IOException(detail, retryEx)
                        } else {
                            @Suppress("DEPRECATION")
                            val detail =
                                    IOException(
                                            """Upload failed after retries. bucket=$firebaseBucket tried: /$path and retry with new filename errors: original=${ex.message}, putBytes=${e2.message}, retry=${retryEx.message}""".trimIndent()
                                    )
                            throw detail
                        }
                    }
                }
            }
        }
    }
}

@Throws(IOException::class)
fun saveImageToLocalCache(context: Context, imageUri: Uri, uid: String): String {
    val receiptsDir = File(context.filesDir, "receipts")
    if (!receiptsDir.exists()) receiptsDir.mkdirs()
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    val fileName = "${uid}_${timestamp}.jpg"
    val outFile = File(receiptsDir, fileName)
    context.contentResolver.openInputStream(imageUri).use { inputStream ->
        if (inputStream == null) throw IOException("Unable to open input stream for URI")
        FileOutputStream(outFile).use { outStream ->
            val buf = ByteArray(4 * 1024)
            var len: Int
            while (true) {
                len = inputStream.read(buf)
                if (len <= 0) break
                outStream.write(buf, 0, len)
            }
            outStream.flush()
        }
    }
    return outFile.toURI().toString()
}

suspend fun scanSaveToFirestore(
        amount: String,
        date: String,
        time: String,
        note: String,
        category: String,
        uri: Uri?,
        context: Context,
        currency: String
) =
        withContext(Dispatchers.IO) {
            val uid =
                    FirebaseAuth.getInstance().currentUser?.uid
                            ?: throw IllegalStateException("User not authenticated")
            var receiptUrl: String? = null
            var usedCloud = false
            uri?.let { imageUri ->
                try {
                    receiptUrl = uploadToFirebaseWithRetries(context, imageUri, uid)
                    usedCloud = true
                    Log.i("ScanSave", "Uploaded to cloud: $receiptUrl")
                } catch (cloudEx: Exception) {
                    Log.w("ScanSave", "Cloud upload failed, trying local fallback", cloudEx)
                    try {
                        receiptUrl = saveImageToLocalCache(context, imageUri, uid)
                        usedCloud = false
                    } catch (localEx: Exception) {
                        Log.e("ScanSave", "Both cloud and local save failed", localEx)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.GINGERBREAD) {
                            throw IOException("Failed to save receipt image", localEx)
                        } else {
                            @Suppress("DEPRECATION")
                            throw IOException("Failed to save receipt image")
                        }
                    }
                }
            }
            val cleanAmount =
                    amount.replace(",", "").toDoubleOrNull()
                            ?: throw IllegalArgumentException("Invalid amount")
            if (cleanAmount <= 0 || cleanAmount > 1000000.0) {
                throw IllegalArgumentException("Amount out of valid range")
            }
            // Optional: Append time to note if time is provided
            val fullNote =
                    if (time.isNotBlank() && note.isNotBlank()) {
                        "${note.trim()} at $time"
                    } else {
                        note.trim()
                    }
            val expenseMap =
                    hashMapOf<String, Any>(
                            "ownerId" to uid,
                            "amount" to cleanAmount,
                            "currency" to currency,
                            "category" to category,
                            "note" to fullNote.take(200),
                            "date" to date,
                            "createdAt" to com.google.firebase.Timestamp.now(),
                            "receiptStoredInCloud" to usedCloud,
                            "source" to "scan"
                    )
            receiptUrl?.let { expenseMap["receiptUrl"] = it }
            FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(uid)
                    .collection("expenses")
                    .add(expenseMap)
                    .await()
            NotificationStateTracker.markExpenseLogged(context)
        }
