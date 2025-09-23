package com.kishan.trackeasy

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowInsetsController
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import coil.compose.rememberAsyncImagePainter
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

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
data class ExpenseCategory(
    val name: String,
    val icon: ImageVector,
    val color: Color
)

val expenseCategories = listOf(
    ExpenseCategory("Food", Icons.Default.Restaurant, Color(0xFFFF6B6B)),
    ExpenseCategory("Transport", Icons.Default.DirectionsCar, Color(0xFF4ECDC4)),
    ExpenseCategory("Shopping", Icons.Default.ShoppingBag, Color(0xFFFFD93D)),
    ExpenseCategory("Entertainment", Icons.Default.Movie, Color(0xFFA8E6CF)),
    ExpenseCategory("Bills", Icons.Default.Receipt, Color(0xFF95E1D3)),
    ExpenseCategory("Health", Icons.Default.LocalHospital, Color(0xFFFF8B94)),
    ExpenseCategory("Education", Icons.Default.School, Color(0xFF6C5CE7)),
    ExpenseCategory("Other", Icons.Default.MoreHoriz, Color(0xFFB2B2B2))
)

/* ============================================================
   ACTIVITY
   ============================================================ */
class AddExpenseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Let compose handle window insets
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Hide the system navigation bar for this Activity (immersive-ish).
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
            var isDark by remember { mutableStateOf(false) }
            var currency by remember { mutableStateOf("₹") }
            var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
            var startingBalance by remember { mutableStateOf(0.0) } // Added for balance check

            LaunchedEffect(Unit) {
                try {
                    val settings = userPreferences.getUserSettings()
                    val uid = FirebaseAuth.getInstance().currentUser?.uid

                    if (uid != null) {
                        val doc = FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(uid)
                            .get()
                            .await()

                        if (doc.exists()) {
                            currency = doc.getString("currency") ?: settings.preferredCurrency ?: "₹"
                            isDark = doc.getString("theme") == "dark"
                            startingBalance = doc.getString("startingBalance")?.toDoubleOrNull() ?: 0.0
                        } else {
                            currency = settings.preferredCurrency ?: "₹"
                        }
                    } else {
                        currency = settings.preferredCurrency ?: "₹"
                    }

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
                                isDark = doc.getString("theme") == "dark"
                                currency = doc.getString("currency") ?: currency
                                startingBalance = doc.getString("startingBalance")?.toDoubleOrNull() ?: startingBalance
                            }
                        }
                }
            }

            if (!settingsLoaded) {
                LoadingScreen()
            } else {
                TrackEasyTheme(
                    themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT
                ) {
                    AddExpenseScreen(
                        currency = currency,
                        walletColor = walletColor,
                        startingBalance = startingBalance,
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
                            setResult(RESULT_OK)
                            finish()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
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
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("AddExpenseActivity", "Could not restore navigation bar: ${e.message}")
        }
    }
}

/* ============================================================
   LOADING SCREEN
   ============================================================ */
@Composable
fun LoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(50.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 4.dp
        )
    }
}

/* ============================================================
   MAIN ADD EXPENSE SCREEN — REDESIGNED
   ============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseScreen(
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

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> receiptUri = uri }

    LaunchedEffect(Unit) {
        val cal = Calendar.getInstance()
        date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
        time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
    }

    Scaffold(
        topBar = {
            ExpenseTopBar(onBack, walletColor)
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 32.dp
                )
        ) {

            AmountInputSection(
                amount = amount,
                currency = currency,
                onAmountChange = {
                    if (it.isEmpty() || it.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) amount = it
                },
                walletColor = walletColor,
                focusManager = focusManager,
                amountFocusRequester = amountFocus,
                onNext = { noteFocus.requestFocus() }
            )

            Spacer(Modifier.height(12.dp))

            CategorySection(
                selectedCategory = selectedCategory,
                onCategoryClick = { showCategoryPicker = true }
            )

            Spacer(Modifier.height(12.dp))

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
                            date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).show()
                },
                onTimeClick = {
                    val cal = Calendar.getInstance()
                    TimePickerDialog(
                        context,
                        { _, h, min ->
                            cal.set(Calendar.HOUR_OF_DAY, h)
                            cal.set(Calendar.MINUTE, min)
                            time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
                        },
                        cal.get(Calendar.HOUR_OF_DAY),
                        cal.get(Calendar.MINUTE),
                        false
                    ).show()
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

            Spacer(Modifier.height(12.dp))

            ReceiptSection(
                receiptUri = receiptUri,
                onAddReceipt = { imagePicker.launch("image/*") },
                onViewReceipt = { showImagePreview = true },
                onRemoveReceipt = { receiptUri = null }
            )

            Spacer(Modifier.height(20.dp))

            SaveButton(
                onClick = {
                    validateExpense(
                        context = context,
                        amount = amount,
                        note = note,
                        walletColor = walletColor,
                        currency = currency,
                        selectedCategory = selectedCategory,
                        date = date,
                        time = time,
                        receiptUri = receiptUri,
                        startingBalance = startingBalance,
                        onInsufficientBalance = {
                            amount = ""
                            note = ""
                            amountFocus.requestFocus()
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
                },
                enabled = amount.isNotEmpty() && !isSaving,
                walletColor = walletColor
            )
        }

        if (showCategoryPicker) {
            CategoryPickerDialog(
                selectedCategory = selectedCategory,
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

        if (isSaving) {
            SavingDialog()
        }
    }
}

/* ============================================================
   VALIDATION + SAVE HELPERS (with balance check and field clearing)
   ============================================================ */
fun validateExpense(
    context: android.content.Context,
    amount: String,
    note: String,
    walletColor: Color,
    currency: String,
    selectedCategory: String,
    date: String,
    time: String,
    receiptUri: Uri?,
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
            Toast.makeText(context, "Amount exceeds maximum limit", Toast.LENGTH_SHORT).show()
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

    // Balance check before proceeding
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val expenseQuery = FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .collection("expenses")
                .get()
                .await()
            val totalExpenses = expenseQuery.documents.sumOf { it.getDouble("amount") ?: 0.0 }

            val incomeQuery = FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .collection("incomes")
                .get()
                .await()
            val totalIncomes = incomeQuery.documents.sumOf { it.getDouble("amount") ?: 0.0 }

            val currentBalance = startingBalance + totalIncomes - totalExpenses

            if (cleanAmount > currentBalance) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        "Insufficient wallet balance. Available: $currency${"%.2f".format(currentBalance)}",
                        Toast.LENGTH_LONG
                    ).show()
                    onInsufficientBalance()
                }
                return@launch
            }

            // All good — proceed
            val map = hashMapOf<String, Any>(
                "ownerId" to uid,
                "amount" to cleanAmount,
                "currency" to currency,
                "category" to selectedCategory,
                "note" to note.trim().take(ValidationLimits.MAX_NOTE_LENGTH),
                "date" to date,
                "time" to time,
                "createdAt" to Timestamp.now(),
                "receiptStoredInCloud" to false
            )

            withContext(Dispatchers.Main) {
                onDone(map)
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Failed to check balance: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

suspend fun uploadReceiptForExpense(
    uid: String,
    uri: Uri
): String? {
    return try {
        val fileName = "receipt_${System.currentTimeMillis()}.jpg"
        val storageRef = FirebaseStorage.getInstance()
            .reference
            .child("expenses/$uid/$fileName")

        val snapshot = storageRef.putFile(uri).await()
        snapshot.storage.downloadUrl.await().toString()
    } catch (e: Exception) {
        Log.e("UploadReceipt", "Failed: ${e.message}")
        null
    }
}

fun saveExpenseToFirestore(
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
                val url = uploadReceiptForExpense(uid, receiptUri)
                if (url != null) {
                    expense["receiptUrl"] = url
                    expense["receiptStoredInCloud"] = true
                }
            }

            firestore.collection("users")
                .document(uid)
                .collection("expenses")
                .add(expense)
                .await()

            Toast.makeText(context, "Expense saved", Toast.LENGTH_SHORT).show()
            delay(300)
            onSaved()

        } catch (e: Exception) {
            Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
        } finally {
            onSavingState(false)
        }
    }
}

/* ============================================================
   TOP BAR — Redesigned
   ============================================================ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseTopBar(onBack: () -> Unit, walletColor: Color) {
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
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.shadow(3.dp)
    )
}

/* ============================================================
   AMOUNT INPUT — Improved Visual Balance
   ============================================================ */
@Composable
fun AmountInputSection(
    amount: String,
    currency: String,
    onAmountChange: (String) -> Unit,
    walletColor: Color,
    focusManager: androidx.compose.ui.focus.FocusManager,
    amountFocusRequester: FocusRequester,
    onNext: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFF5252).copy(alpha = 0.08f)
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                "Enter Amount",
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )

            Spacer(Modifier.height(18.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    currency,
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFF5252)
                )

                Spacer(Modifier.width(8.dp))

                OutlinedTextField(
                    value = amount,
                    onValueChange = onAmountChange,
                    placeholder = {
                        Text(
                            "0.00",
                            style = MaterialTheme.typography.displayMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        )
                    },
                    textStyle = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { onNext() }
                    ),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .width(220.dp)
                        .focusRequester(amountFocusRequester)
                )
            }
        }
    }
}

/* ============================================================
   CATEGORY SECTION — Cleaner + More Balanced UI
   ============================================================ */
@Composable
fun CategorySection(
    selectedCategory: String,
    onCategoryClick: () -> Unit
) {
    val category = expenseCategories.find { it.name == selectedCategory }
        ?: expenseCategories.first()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCategoryClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .padding(18.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = category.color.copy(alpha = 0.15f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = category.color,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(Modifier.width(16.dp))

                Column {
                    Text(
                        "Category",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        category.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/* ============================================================
   DETAILS SECTION — Cleaner Layout + Better Responsiveness
   ============================================================ */
@Composable
fun DetailsSection(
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
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .padding(18.dp)
                .fillMaxWidth()
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onDateClick),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.DateRange,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            date,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onTimeClick),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            time,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                label = { Text("Add note (optional)") },
                placeholder = {
                    Text("What was this expense for?")
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                supportingText = {
                    Text(
                        "${note.length}/${ValidationLimits.MAX_NOTE_LENGTH}",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(noteFocusRequester),
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() })
            )
        }
    }
}

/* ============================================================
   RECEIPT SECTION — Cleaner + Better Spacing
   ============================================================ */
@Composable
fun ReceiptSection(
    receiptUri: Uri?,
    onAddReceipt: () -> Unit,
    onViewReceipt: () -> Unit,
    onRemoveReceipt: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        if (receiptUri == null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onAddReceipt)
                    .padding(16.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Attach Receipt",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Take photo or choose from gallery",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Card(
                    modifier = Modifier
                        .size(80.dp)
                        .clickable(onClick = onViewReceipt),
                    shape = RoundedCornerShape(14.dp),
                    elevation = CardDefaults.cardElevation(2.dp)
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
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Tap to preview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(10.dp))

                    Row {
                        TextButton(onClick = onAddReceipt) {
                            Text("Change")
                        }
                        TextButton(
                            onClick = onRemoveReceipt,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }
        }
    }
}

/* ============================================================
   SAVE BUTTON — Polished + Modern
   ============================================================ */
@Composable
fun SaveButton(
    onClick: () -> Unit,
    enabled: Boolean,
    walletColor: Color
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = ""
    )

    Button(
        onClick = {
            pressed = true
            onClick()
            pressed = false
        },
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = walletColor,
            disabledContainerColor = walletColor.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .height(56.dp)
            .scale(scale),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(
            "Save Expense",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        )
    }
}

/* ============================================================
   CATEGORY PICKER DIALOG — Cleaner Grid
   ============================================================ */
@Composable
fun CategoryPickerDialog(
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Choose Category",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                expenseCategories.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { category ->
                            Column(
                                modifier = Modifier
                                    .padding(8.dp)
                                    .clickable { onCategorySelected(category.name) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .background(
                                            category.color.copy(alpha = 0.2f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        category.icon,
                                        contentDescription = null,
                                        tint = category.color,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    category.name,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

/* ============================================================
   IMAGE PREVIEW DIALOG
   ============================================================ */
@Composable
fun ImagePreviewDialog(
    imageUri: Uri,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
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
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(20.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = null,
                    tint = Color.White
                )
            }
        }
    }
}

/* ============================================================
   SAVING DIALOG
   ============================================================ */
@Composable
fun SavingDialog() {
    Dialog(onDismissRequest = {}) {
        Card(
            shape = RoundedCornerShape(18.dp),
            elevation = CardDefaults.cardElevation(6.dp)
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(42.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "Saving expense...",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}