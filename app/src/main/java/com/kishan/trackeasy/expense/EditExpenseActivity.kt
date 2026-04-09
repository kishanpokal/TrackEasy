package com.kishan.trackeasy.expense

import com.kishan.trackeasy.data.UserPreferences

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import android.os.Build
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
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// Safe parser: reads both Timestamp and String dates
fun getDisplayDateAndTime(rawDate: Any?): Pair<String, String> {
        return when (rawDate) {
                is Timestamp -> {
                        val date = rawDate.toDate()
                        val dateStr =
                                SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(date)
                        val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(date)
                        Pair(dateStr, timeStr)
                }
                is String -> {
                        try {
                                val fullFormat =
                                        SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.getDefault())
                                val dateOnlyFormat =
                                        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                                val parsed =
                                        fullFormat.parse(rawDate) ?: dateOnlyFormat.parse(rawDate)
                                if (parsed != null) {
                                        val dateStr = dateOnlyFormat.format(parsed)
                                        val timeStr =
                                                SimpleDateFormat("hh:mm a", Locale.getDefault())
                                                        .format(parsed)
                                        return Pair(dateStr, timeStr)
                                }
                        } catch (e: Exception) {
                                /* fall through */
                        }
                        val timeStr =
                                if (rawDate.contains(Regex("\\d{1,2}:\\d{2} [AP]M"))) {
                                        rawDate.substringAfterLast(" ", "12:00 PM")
                                } else "12:00 PM"
                        Pair(
                                rawDate.takeIf { it.matches(Regex(".+ \\d{4}")) } ?: "01 Jan 2025",
                                timeStr
                        )
                }
                else -> Pair("01 Jan 2025", "12:00 PM")
        }
}

class EditExpenseActivity : ComponentActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
                super.onCreate(savedInstanceState)

                WindowCompat.setDecorFitsSystemWindows(window, false)
                try {
                        val controller = WindowInsetsControllerCompat(window, window.decorView)
                        controller.systemBarsBehavior =
                                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.navigationBars())
                } catch (e: Exception) {
                        Log.w("EditExpenseActivity", "Could not hide navigation bar: ${e.message}")
                }

                val userPreferences = UserPreferences(this)
                val transaction =
                        intent.getSerializableExtra("transaction") as? Transaction
                                ?: return finish()

                setContent {
                        var settingsLoaded by remember { mutableStateOf(false) }
                        var userTheme by remember { mutableStateOf("light") }
                        var currency by remember { mutableStateOf("₹") }
                        var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
                        var startingBalance by remember { mutableStateOf(0.0) }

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
                                                                doc.getString("currency")
                                                                        ?: settings.preferredCurrency
                                                                                ?: "₹"
                                                        userTheme = doc.getString("theme") ?: "light"
                                                        startingBalance =
                                                                doc.getString("startingBalance")
                                                                        ?.toDoubleOrNull()
                                                                        ?: 0.0
                                                } else {
                                                        currency = settings.preferredCurrency ?: "₹"
                                                }
                                        } else {
                                                currency = settings.preferredCurrency ?: "₹"
                                        }
                                        settings.preferredWalletColor?.let { colorHex ->
                                                try {
                                                        walletColor = Color(colorHex.toColorInt())
                                                } catch (e: Exception) {}
                                        }
                                } catch (e: Exception) {
                                        currency =
                                                userPreferences.getUserSettings().preferredCurrency
                                                        ?: "₹"
                                } finally {
                                        settingsLoaded = true
                                }
                        }

                        if (!settingsLoaded) {
                                LoadingScreen(walletColor)
                        } else {
                                TrackEasyTheme(
                                        themeMode = when (userTheme) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }
                                ) {
                                        EditExpenseScreen(
                                                transaction = transaction,
                                                currency = currency,
                                                walletColor = walletColor,
                                                startingBalance = startingBalance,
                                                onBack = {
                                                        finish()
                                                        if (Build.VERSION.SDK_INT >=
                                                                        Build.VERSION_CODES
                                                                                .UPSIDE_DOWN_CAKE
                                                        ) {
                                                                overrideActivityTransition(
                                                                        OVERRIDE_TRANSITION_CLOSE,
                                                                        0,
                                                                        0
                                                                )
                                                        } else {
                                                                @Suppress("DEPRECATION")
                                                                overridePendingTransition(0, 0)
                                                        }
                                                },
                                                onSaved = {
                                                        setResult(RESULT_OK)
                                                        finish()
                                                        if (Build.VERSION.SDK_INT >=
                                                                        Build.VERSION_CODES
                                                                                .UPSIDE_DOWN_CAKE
                                                        ) {
                                                                overrideActivityTransition(
                                                                        OVERRIDE_TRANSITION_CLOSE,
                                                                        0,
                                                                        0
                                                                )
                                                        } else {
                                                                @Suppress("DEPRECATION")
                                                                overridePendingTransition(0, 0)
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
MAIN EDIT EXPENSE SCREEN — REDESIGNED
============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditExpenseScreen(
        transaction: Transaction,
        currency: String,
        walletColor: Color,
        startingBalance: Double,
        onBack: () -> Unit,
        onSaved: () -> Unit
) {
        val uid_cat = FirebaseAuth.getInstance().currentUser?.uid ?: return
        var userType by remember { mutableStateOf("normal") }
        LaunchedEffect(uid_cat) {
                FirebaseFirestore.getInstance().collection("users").document(uid_cat).get().addOnSuccessListener { snap ->
                        userType = snap.getString("userType") ?: "normal"
                }
        }
        val repository = remember { CategoryRepository() }
        val factory = remember(uid_cat, userType) { CategoryViewModelFactory(repository, uid_cat, userType) }
        val categoryViewModel: CategoryViewModel = viewModel(factory = factory)
        val expenseCategories by categoryViewModel.expenseCategories.collectAsStateWithLifecycle(initialValue = emptyList())

        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current

        val initialDateTime = remember(transaction.date) { getDisplayDateAndTime(transaction.date) }

        val amountFocus = remember { FocusRequester() }
        val noteFocus = remember { FocusRequester() }

        var amount by rememberSaveable {
                mutableStateOf(
                        if (transaction.amount % 1.0 == 0.0) transaction.amount.toInt().toString()
                        else com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(transaction.amount)
                )
        }
        var selectedCategory by rememberSaveable { mutableStateOf(transaction.category) }
        var note by rememberSaveable { mutableStateOf(transaction.note) }
        var date by rememberSaveable { mutableStateOf(initialDateTime.first) }
        var time by rememberSaveable { mutableStateOf(initialDateTime.second) }
        var receiptUri by remember {
                mutableStateOf<Uri?>(
                        transaction.receiptUrl?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                )
        }
        var showImagePreview by remember { mutableStateOf(false) }
        var isSaving by remember { mutableStateOf(false) }
        var showCategoryPicker by remember { mutableStateOf(false) }

        val imagePicker =
                rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                        receiptUri = uri
                }
        val originalReceiptUrl = transaction.receiptUrl ?: ""

        // Staggered Animation State
        var startAnimations by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
                delay(100)
                startAnimations = true
        }

        fun validateAndSave() {
                keyboardController?.hide()
                focusManager.clearFocus(true)
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid == null) {
                        Toast.makeText(context, "Please sign in", Toast.LENGTH_SHORT).show()
                        return
                }

                val cleanAmount = amount.replace(",", "").toDoubleOrNull()
                if (cleanAmount == null ||
                                cleanAmount <= 0 ||
                                cleanAmount > ValidationLimits.MAX_AMOUNT ||
                                cleanAmount < ValidationLimits.MIN_AMOUNT
                ) {
                        Toast.makeText(context, "Invalid amount", Toast.LENGTH_SHORT).show()
                        return
                }

                val cleanNote = note.trim().take(ValidationLimits.MAX_NOTE_LENGTH)

                scope.launch {
                        isSaving = true
                        try {
                                val docRef =
                                        FirebaseFirestore.getInstance()
                                                .collection("users")
                                                .document(uid)
                                                .collection("expenses")
                                                .document(transaction.id)
                                val docSnap = docRef.get().await()
                                if (!docSnap.exists()) {
                                        Toast.makeText(
                                                        context,
                                                        "Expense not found.",
                                                        Toast.LENGTH_LONG
                                                )
                                                .show()
                                        isSaving = false
                                        return@launch
                                }

                                val docOwnerId = docSnap.getString("ownerId")
                                if (docOwnerId != null && docOwnerId != uid) {
                                        Toast.makeText(
                                                        context,
                                                        "Permission denied.",
                                                        Toast.LENGTH_LONG
                                                )
                                                .show()
                                        isSaving = false
                                        return@launch
                                }

                                // Balance check
                                val expenseQuery =
                                        FirebaseFirestore.getInstance()
                                                .collection("users")
                                                .document(uid)
                                                .collection("expenses")
                                                .get()
                                                .await()
                                val totalExpenses =
                                        expenseQuery.documents.sumOf {
                                                it.getDouble("amount") ?: 0.0
                                        }
                                val incomeQuery =
                                        FirebaseFirestore.getInstance()
                                                .collection("users")
                                                .document(uid)
                                                .collection("incomes")
                                                .get()
                                                .await()
                                val totalIncomes =
                                        incomeQuery.documents.sumOf {
                                                it.getDouble("amount") ?: 0.0
                                        }
                                val currentBalance = startingBalance + totalIncomes - totalExpenses
                                val maxAllowable = currentBalance + transaction.amount

                                if (cleanAmount > maxAllowable) {
                                        Toast.makeText(
                                                        context,
                                                        "Insufficient wallet balance. Available: $currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(maxAllowable)}",
                                                        Toast.LENGTH_LONG
                                                )
                                                .show()
                                        isSaving = false
                                        return@launch
                                }

                                var newReceiptUrl: String? = originalReceiptUrl
                                if (receiptUri != null) {
                                        val currentUriStr = receiptUri.toString()
                                        if (currentUriStr != originalReceiptUrl) {
                                                try {
                                                        val receiptsDir = java.io.File(context.filesDir, "receipts").apply { mkdirs() }
                                                        val localFile = java.io.File(receiptsDir, "receipt_${System.currentTimeMillis()}.jpg")
                                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                                context.contentResolver.openInputStream(receiptUri!!)?.use { input ->
                                                                        java.io.FileOutputStream(localFile).use { output ->
                                                                                input.copyTo(output)
                                                                        }
                                                                }
                                                        }
                                                        newReceiptUrl = localFile.absolutePath
                                                } catch (e: Exception) {
                                                        Log.e(
                                                                "EditExpense",
                                                                "Receipt upload failed",
                                                                e
                                                        )
                                                }
                                        }
                                } else if (originalReceiptUrl.isNotEmpty()) {
                                        newReceiptUrl = ""
                                }

                                val updateMap =
                                        hashMapOf<String, Any>(
                                                "amount" to cleanAmount,
                                                "category" to selectedCategory,
                                                "note" to cleanNote,
                                                "date" to date,
                                                "time" to time,
                                                "ownerId" to uid
                                        )
                                if (newReceiptUrl != originalReceiptUrl) {
                                        updateMap["receiptUrl"] = newReceiptUrl as Any
                                        updateMap["receiptStoredInCloud"] = false
                                }

                                docRef.update(updateMap).await()
                                DailyNotificationWorker.triggerImmediateChecks(context)
                                Toast.makeText(context, "Expense updated", Toast.LENGTH_SHORT)
                                        .show()
                                delay(300)
                                onSaved()
                        } catch (e: Exception) {
                                Log.e("EditExpense", "Save flow failed: ${e.message}", e)
                                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_LONG)
                                        .show()
                                isSaving = false
                        }
                }
        }

        Scaffold(
                topBar = { EditExpenseTopBar(onBack) },
                containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        AnimatedBackgroundMesh()

                        Column(
                                modifier =
                                        Modifier.fillMaxSize()
                                                .verticalScroll(rememberScrollState())
                                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                                // 1. Amount
                                EditExpenseAnimatedEntry(visible = startAnimations, delay = 100) {
                                        AmountInputSection(
                                                amount = amount,
                                                currency = currency,
                                                onAmountChange = {
                                                        if (it.isEmpty() ||
                                                                        it.matches(
                                                                                Regex(
                                                                                        "^\\d{0,7}(\\.\\d{0,2})?$"
                                                                                )
                                                                        )
                                                        )
                                                                amount = it
                                                },
                                                amountFocusRequester = amountFocus,
                                                onNext = { noteFocus.requestFocus() }
                                        )
                                }

                                Spacer(Modifier.height(24.dp))

                                // 2. Category
                                EditExpenseAnimatedEntry(visible = startAnimations, delay = 200) {
                                        CategorySection(
                                                selectedCategory = selectedCategory,
                                                expenseCategories = expenseCategories,
                                                onCategoryClick = {
                                                        keyboardController?.hide()
                                                        focusManager.clearFocus(true)
                                                        showCategoryPicker = true
                                                }
                                        )
                                }

                                Spacer(Modifier.height(16.dp))

                                // 3. Details
                                EditExpenseAnimatedEntry(visible = startAnimations, delay = 300) {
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
                                                                                                .format(
                                                                                                        cal.time
                                                                                                )
                                                                        },
                                                                        cal.get(Calendar.YEAR),
                                                                        cal.get(Calendar.MONTH),
                                                                        cal.get(
                                                                                Calendar.DAY_OF_MONTH
                                                                        )
                                                                )
                                                                .show()
                                                },
                                                onTimeClick = {
                                                        val cal = Calendar.getInstance()
                                                        TimePickerDialog(
                                                                        context,
                                                                        { _, h, min ->
                                                                                cal.set(
                                                                                        Calendar.HOUR_OF_DAY,
                                                                                        h
                                                                                )
                                                                                cal.set(
                                                                                        Calendar.MINUTE,
                                                                                        min
                                                                                )
                                                                                time =
                                                                                        SimpleDateFormat(
                                                                                                        "hh:mm a",
                                                                                                        Locale.getDefault()
                                                                                                )
                                                                                                .format(
                                                                                                        cal.time
                                                                                                )
                                                                        },
                                                                        cal.get(
                                                                                Calendar.HOUR_OF_DAY
                                                                        ),
                                                                        cal.get(Calendar.MINUTE),
                                                                        false
                                                                )
                                                                .show()
                                                },
                                                onNoteChange = {
                                                        if (it.length <=
                                                                        ValidationLimits
                                                                                .MAX_NOTE_LENGTH
                                                        )
                                                                note = it
                                                },
                                                noteFocusRequester = noteFocus,
                                                onDone = {
                                                        keyboardController?.hide()
                                                        focusManager.clearFocus(true)
                                                }
                                        )
                                }

                                Spacer(Modifier.height(16.dp))

                                // 4. Receipt
                                EditExpenseAnimatedEntry(visible = startAnimations, delay = 400) {
                                        ReceiptSection(
                                                receiptUri = receiptUri,
                                                onAddReceipt = { imagePicker.launch("image/*") },
                                                onViewReceipt = { showImagePreview = true },
                                                onRemoveReceipt = { receiptUri = null }
                                        )
                                }

                                Spacer(Modifier.height(40.dp))

                                // 5. Save Button
                                EditExpenseAnimatedEntry(visible = startAnimations, delay = 500) {
                                        SaveButton(
                                                isSaving = isSaving,
                                                enabled = amount.isNotEmpty() && !isSaving,
                                                walletColor = walletColor,
                                                onClick = { validateAndSave() }
                                        )
                                }
                                Spacer(Modifier.height(40.dp))
                        }
                }

                if (showCategoryPicker) {
                        CategoryBottomSheet(
                                selectedCategory = selectedCategory,
                                expenseCategories = expenseCategories,
                                onCategorySelected = {
                                        selectedCategory = it
                                        showCategoryPicker = false
                                },
                                onDismiss = { showCategoryPicker = false }
                        )
                }

                if (receiptUri != null && showImagePreview) {
                        ImagePreviewDialog(
                                imageUri = receiptUri!!,
                                onDismiss = { showImagePreview = false }
                        )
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
private fun EditExpenseAnimatedEntry(
        visible: Boolean,
        delay: Int,
        content: @Composable () -> Unit
) {
        AnimatedVisibility(
                visible = visible,
                enter =
                        slideInVertically(
                                initialOffsetY = { 60 },
                                animationSpec =
                                        tween(
                                                600,
                                                delayMillis = delay,
                                                easing = FastOutSlowInEasing
                                        )
                        ) + fadeIn(animationSpec = tween(600, delayMillis = delay))
        ) { content() }
}

/* ============================================================
TOP BAR
============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditExpenseTopBar(onBack: () -> Unit) {
        TopAppBar(
                title = {
                        Text(
                                "Edit Expense",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                        )
                },
                navigationIcon = {
                        IconButton(onClick = onBack) {
                                Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back"
                                )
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
                                                                        fontWeight =
                                                                                FontWeight.Bold,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurface
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.2f
                                                                                        )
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
private fun CategorySection(selectedCategory: String, expenseCategories: List<Category>, onCategoryClick: () -> Unit) {
        val category =
                expenseCategories.find { it.name == selectedCategory } ?: expenseCategories.firstOrNull() ?: Category(name = "Unknown", color = "#808080")

        Card(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onCategoryClick),
                shape = RoundedCornerShape(24.dp),
                colors =
                        CardDefaults.cardColors(
                                containerColor =
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                border =
                        BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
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
                                                                Color(android.graphics.Color.parseColor(category.color)).copy(alpha = 0.2f),
                                                                RoundedCornerShape(16.dp)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Box(
                                                modifier = Modifier.size(28.dp)
                                                        .background(Color(android.graphics.Color.parseColor(category.color)), CircleShape)
                                        )
                                }
                                Spacer(Modifier.width(16.dp))
                                Column {
                                        Text(
                                                "Category",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                                category.name,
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
                border =
                        BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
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
                                modifier =
                                        Modifier.fillMaxWidth().focusRequester(noteFocusRequester),
                                shape = RoundedCornerShape(16.dp),
                                colors =
                                        OutlinedTextFieldDefaults.colors(
                                                unfocusedContainerColor =
                                                        MaterialTheme.colorScheme.surface,
                                                focusedContainerColor =
                                                        MaterialTheme.colorScheme.surface,
                                                unfocusedBorderColor = Color.Transparent,
                                                focusedBorderColor =
                                                        MaterialTheme.colorScheme.primary.copy(
                                                                alpha = 0.5f
                                                        )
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
                        Text(
                                text,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                        )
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
                border =
                        BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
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
                                        modifier =
                                                Modifier.size(70.dp)
                                                        .clickable(onClick = onViewReceipt),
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
                                                                        Modifier.padding(
                                                                                horizontal = 12.dp,
                                                                                vertical = 6.dp
                                                                        ),
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold
                                                        )
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                Surface(
                                                        onClick = onRemoveReceipt,
                                                        shape = RoundedCornerShape(8.dp),
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .errorContainer
                                                ) {
                                                        Text(
                                                                "Remove",
                                                                modifier =
                                                                        Modifier.padding(
                                                                                horizontal = 12.dp,
                                                                                vertical = 6.dp
                                                                        ),
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onErrorContainer
                                                        )
                                                }
                                        }
                                }
                        }
                }
        }
}

/* ============================================================
SAVE BUTTON
============================================================ */
@Composable
private fun SaveButton(
        isSaving: Boolean,
        enabled: Boolean,
        walletColor: Color,
        onClick: () -> Unit
) {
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
                colors =
                        ButtonDefaults.buttonColors(
                                containerColor = walletColor,
                                disabledContainerColor = walletColor.copy(alpha = 0.5f)
                        ),
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(20.dp)
        ) {
                AnimatedContent(
                        targetState = localClicked || isSaving,
                        label = "SaveButtonState"
                ) { saving ->
                        if (saving) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                color = Color.White,
                                                strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                                "Updating Expense...",
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                fontSize = 16.sp
                                        )
                                }
                        } else {
                                Text(
                                        "Update Expense",
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 18.sp
                                )
                        }
                }
        }
}

/* ============================================================
MODAL BOTTOM SHEET FOR CATEGORY
============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryBottomSheet(
        selectedCategory: String,
        expenseCategories: List<Category>,
        onCategorySelected: (String) -> Unit,
        onDismiss: () -> Unit
) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
        ) {
                Column(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                        Text(
                                "Choose Category",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(24.dp))

                        expenseCategories.chunked(4).forEach { row ->
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                        row.forEach { category ->
                                                val isSelected = category.name == selectedCategory
                                                Column(
                                                        modifier =
                                                                Modifier.weight(1f)
                                                                        .clickable {
                                                                                onCategorySelected(
                                                                                        category.name
                                                                                )
                                                                        }
                                                                        .padding(vertical = 8.dp),
                                                        horizontalAlignment =
                                                                Alignment.CenterHorizontally
                                                ) {
                                                        Box(
                                                                modifier =
                                                                        Modifier.size(60.dp)
                                                                                .background(
                                                                                        if (isSelected)
                                                                                                Color(android.graphics.Color.parseColor(category.color))
                                                                                        else
                                                                                                Color(android.graphics.Color.parseColor(category.color))
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.15f
                                                                                                        ),
                                                                                        RoundedCornerShape(
                                                                                                18.dp
                                                                                        )
                                                                                ),
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                Box(
                                                                        modifier = Modifier.size(30.dp)
                                                                                .background(if (isSelected) Color.White else Color(android.graphics.Color.parseColor(category.color)), CircleShape)
                                                                )
                                                        }
                                                        Spacer(Modifier.height(8.dp))
                                                        Text(
                                                                category.name,
                                                                fontSize = 12.sp,
                                                                fontWeight =
                                                                        if (isSelected)
                                                                                FontWeight.Bold
                                                                        else FontWeight.Normal,
                                                                textAlign = TextAlign.Center,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                        )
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
                                                .background(
                                                        Color.Black.copy(alpha = 0.6f),
                                                        CircleShape
                                                )
                        ) { Icon(Icons.Default.Close, null, tint = Color.White) }
                }
        }
}
