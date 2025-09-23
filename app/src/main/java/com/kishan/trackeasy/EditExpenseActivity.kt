package com.kishan.trackeasy

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import coil.compose.rememberAsyncImagePainter
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

// Safe parser: reads both Timestamp and String dates
fun getDisplayDateAndTime(rawDate: Any?): Pair<String, String> {
    return when (rawDate) {
        is Timestamp -> {
            val date = rawDate.toDate()
            val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(date)
            val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(date)
            Pair(dateStr, timeStr)
        }
        is String -> {
            // Try to parse "23 Nov 2025 03:30 PM" or just "23 Nov 2025"
            try {
                val fullFormat = SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.getDefault())
                val dateOnlyFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                val parsed = fullFormat.parse(rawDate) ?: dateOnlyFormat.parse(rawDate)
                if (parsed != null) {
                    val dateStr = dateOnlyFormat.format(parsed)
                    val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(parsed)
                    return Pair(dateStr, timeStr)
                }
            } catch (e: Exception) { /* fall through */ }
            // Fallback: assume it's just date
            val timeStr = if (rawDate.contains(Regex("\\d{1,2}:\\d{2} [AP]M"))) {
                rawDate.substringAfterLast(" ", "12:00 PM")
            } else "12:00 PM"
            Pair(rawDate.takeIf { it.matches(Regex(".+ \\d{4}")) } ?: "01 Jan 2025", timeStr)
        }
        else -> Pair("01 Jan 2025", "12:00 PM")
    }
}

class EditExpenseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val userPreferences = UserPreferences(this)
        val transaction = intent.getSerializableExtra("transaction") as? Transaction
            ?: return finish()
        setContent {
            var settingsLoaded by remember { mutableStateOf(false) }
            var isDark by remember { mutableStateOf(false) }
            var currency by remember { mutableStateOf("₹") }
            var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
            var startingBalance by remember { mutableStateOf(0.0) }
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
                        } catch (e: Exception) {
                            Log.e("EditExpense", "Invalid color: $colorHex", e)
                        }
                    }
                } catch (e: Exception) {
                    currency = userPreferences.getUserSettings().preferredCurrency ?: "₹"
                } finally {
                    settingsLoaded = true
                }
            }
            if (!settingsLoaded) {
                EditLoadingScreen()
            } else {
                TrackEasyTheme(
                    themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT
                ) {
                    EditExpenseScreen(
                        transaction = transaction,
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
}

@Composable
fun EditLoadingScreen() {
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditExpenseScreen(
    transaction: Transaction,
    currency: String,
    walletColor: Color,
    startingBalance: Double,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    // Parse initial date/time safely from Firestore (supports both String and Timestamp)
    val initialDateTime = remember(transaction.date) {
        getDisplayDateAndTime(transaction.date)
    }
    var amount by rememberSaveable { mutableStateOf("%.2f".format(transaction.amount)) }
    var selectedCategory by rememberSaveable { mutableStateOf(transaction.category) }
    var note by rememberSaveable { mutableStateOf(transaction.note) }
    var date by rememberSaveable { mutableStateOf(initialDateTime.first) }
    var time by rememberSaveable { mutableStateOf(initialDateTime.second) }
    var receiptUri by remember { mutableStateOf<Uri?>(transaction.receiptUrl?.let { Uri.parse(it) }) }
    var showImagePreview by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> receiptUri = uri }
    val originalReceiptUrl = transaction.receiptUrl ?: ""
    fun validateAndSave() {
        keyboardController?.hide()
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Toast.makeText(context, "Please sign in", Toast.LENGTH_SHORT).show()
            return
        }
        // debug toast to help trace permission issues
// Toast.makeText(context, "DEBUG saving as uid=$uid doc=${transaction.id}", Toast.LENGTH_LONG).show()
        Log.d("EditExpense", "Saving expense id=${transaction.id} as uid=$uid")
        val cleanAmount = amount.replace(",", "").toDoubleOrNull()
        if (cleanAmount == null || cleanAmount <= 0 || cleanAmount > ValidationLimits.MAX_AMOUNT || cleanAmount < ValidationLimits.MIN_AMOUNT) {
            Toast.makeText(context, "Invalid amount", Toast.LENGTH_SHORT).show()
            return
        }
        // IMPORTANT: keep same shape as AddExpense -> date & time as strings.
        scope.launch {
            isSaving = true
            try {
                // Pre-check doc exists under current user's path
                val docRef = FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(uid)
                    .collection("expenses")
                    .document(transaction.id)
                val docSnap = docRef.get().await()
                if (!docSnap.exists()) {
                    Toast.makeText(context, "Expense not found (may be deleted).", Toast.LENGTH_LONG).show()
                    isSaving = false
                    return@launch
                }
                // If your rules include ownerId checks, ensure owner matches (optional)
                val docOwnerId = docSnap.getString("ownerId")
                if (docOwnerId != null && docOwnerId != uid) {
                    Toast.makeText(context, "Permission denied: you don't own this expense.", Toast.LENGTH_LONG).show()
                    isSaving = false
                    return@launch
                }

                // ----- Compute current balance like in MainActivity -----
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
                val maxAllowable = currentBalance + transaction.amount
                if (cleanAmount > maxAllowable) {
                    Toast.makeText(context, "Insufficient wallet balance. Available: $currency${"%.2f".format(maxAllowable)}", Toast.LENGTH_LONG).show()
                    isSaving = false
                    return@launch
                }
                // ------------------------------------------------------------

                // --- Receipt upload / removal ---
                var newReceiptUrl: String? = originalReceiptUrl
                if (receiptUri != null) {
                    val currentUriStr = receiptUri.toString()
                    if (currentUriStr != originalReceiptUrl) {
                        val fileName = "receipt_${System.currentTimeMillis()}.jpg"
                        val ref = FirebaseStorage.getInstance().reference.child("expenses/$uid/$fileName")
                        ref.putFile(receiptUri!!).await()
                        newReceiptUrl = ref.downloadUrl.await().toString()
                    }
                } else if (originalReceiptUrl.isNotEmpty()) {
                    // User removed the receipt: set empty string
                    newReceiptUrl = ""
                }
                // --- Build update map that matches your security rules' validFields
                val updateMap = hashMapOf<String, Any>(
                    "amount" to cleanAmount,
                    "category" to selectedCategory,
                    "note" to note.trim().take(ValidationLimits.MAX_NOTE_LENGTH),
                    // store date/time as strings (same as AddExpense)
                    "date" to date,
                    "time" to time,
                    // include ownerId because your rules require it on update
                    "ownerId" to uid
                )
                if (newReceiptUrl != originalReceiptUrl) {
                    updateMap["receiptUrl"] = newReceiptUrl as Any
                }
                // perform update and surface detailed errors
                try {
                    docRef.update(updateMap).await()
                    Toast.makeText(context, "Expense updated", Toast.LENGTH_SHORT).show()
                    delay(300)
                    onSaved()
                } catch (e: Exception) {
                    Log.e("EditExpense", "Firestore update failed: ${e.message}", e)
                    Toast.makeText(context, "Failed to update: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Log.e("EditExpense", "Save flow failed: ${e.message}", e)
                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isSaving = false
            }
        }
    }
    Scaffold(
        topBar = { EditExpenseTopBar(onBack, walletColor) }
        // bottomBar / phone navigation removed per request
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            EditAmountInputSection(amount, currency, { newVal ->
                // accept only numeric with up to 2 decimals
                val sanitized = newVal.filter { it.isDigit() || it == '.' }
                if (sanitized.isEmpty() || sanitized.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                    amount = sanitized
                }
            }, walletColor, focusManager)
            EditCategorySection(selectedCategory) { showCategoryPicker = true }
            EditDetailsSection(
                date = date,
                time = time,
                note = note,
                onDateClick = {
                    val cal = Calendar.getInstance()
                    DatePickerDialog(context, { _, y, m, d ->
                        cal.set(y, m, d)
                        date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                },
                onTimeClick = {
                    val cal = Calendar.getInstance()
                    TimePickerDialog(context, { _, h, min ->
                        cal.set(Calendar.HOUR_OF_DAY, h)
                        cal.set(Calendar.MINUTE, min)
                        time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
                    }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show()
                },
                onNoteChange = { if (it.length <= ValidationLimits.MAX_NOTE_LENGTH) note = it },
                noteFocusRequester = FocusRequester(),
                onDone = { keyboardController?.hide(); focusManager.clearFocus(true) }
            )
            EditReceiptSection(receiptUri, { imagePicker.launch("image/*") }, { showImagePreview = true }, { receiptUri = null })
            EditSaveButton(onClick = { validateAndSave() }, enabled = amount.isNotEmpty() && !isSaving, walletColor = walletColor)
        }
        if (showCategoryPicker) {
            EditCategoryPickerDialog(selectedCategory, { selectedCategory = it; showCategoryPicker = false }, { showCategoryPicker = false })
        }
        if (showImagePreview && receiptUri != null) {
            EditImagePreviewDialog(receiptUri!!) { showImagePreview = false }
        }
        if (isSaving) EditSavingDialog()
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditExpenseTopBar(
    onBack: () -> Unit,
    walletColor: Color
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    "Edit Expense",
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
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.shadow(4.dp)
    )
}
@Composable
fun EditAmountInputSection(
    amount: String,
    currency: String,
    onAmountChange: (String) -> Unit,
    walletColor: Color,
    focusManager: androidx.compose.ui.focus.FocusManager
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFF5252).copy(alpha = 0.08f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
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
                        Text("0.00", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                    },
                    textStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent),
                    modifier = Modifier.width(200.dp)
                )
            }
        }
    }
}
@Composable
fun EditCategorySection(
    selectedCategory: String,
    onCategoryClick: () -> Unit
) {
    val category = expenseCategories.find { cat -> cat.name == selectedCategory } ?: expenseCategories[0]
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(onClick = { onCategoryClick() }),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(color = category.color.copy(alpha = 0.15f), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = category.icon, contentDescription = null, tint = category.color, modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(category.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Change category", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable
fun EditDetailsSection(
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    modifier = Modifier.weight(1f).clickable(onClick = { onDateClick() }),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(date, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f).clickable(onClick = { onTimeClick() }),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(time, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                label = { Text("Add note (optional)") },
                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                supportingText = { Text("${note.length}/${ValidationLimits.MAX_NOTE_LENGTH}", style = MaterialTheme.typography.bodySmall) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().focusRequester(noteFocusRequester),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() })
            )
        }
    }
}
@Composable
fun EditReceiptSection(
    receiptUri: Uri?,
    onAddReceipt: () -> Unit,
    onViewReceipt: () -> Unit,
    onRemoveReceipt: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        if (receiptUri == null) {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable(onClick = { onAddReceipt() }).padding(16.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            ) {
                Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Attach Receipt", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("Take photo or choose from gallery", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Card(modifier = Modifier.size(80.dp).clickable(onClick = { onViewReceipt() }), shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(2.dp)) {
                    Image(painter = rememberAsyncImagePainter(receiptUri), contentDescription = "Receipt", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Receipt attached", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text("Tap to preview", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row {
                        TextButton(onClick = onAddReceipt) { Text("Change") }
                        TextButton(onClick = onRemoveReceipt, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Remove") }
                    }
                }
            }
        }
    }
}
@Composable
fun EditSaveButton(
    onClick: () -> Unit,
    enabled: Boolean,
    walletColor: Color
) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "button_scale"
    )
    Button(
        onClick = { isPressed = true; onClick(); isPressed = false },
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = walletColor, disabledContainerColor = walletColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().padding(20.dp).scale(scale),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text("Update Expense", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = Color.White))
    }
}
@Composable
fun EditCategoryPickerDialog(
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth().padding(24.dp), shape = RoundedCornerShape(28.dp)) {
            Column(modifier = Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Choose Category", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(32.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    expenseCategories.take(4).forEach { cat ->
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(modifier = Modifier.size(56.dp).background(cat.color.copy(0.12f), CircleShape).then(if (cat.name == selectedCategory) Modifier.scale(1.1f) else Modifier).clickable { onCategorySelected(cat.name) }, contentAlignment = Alignment.Center) {
                                Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(cat.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    expenseCategories.drop(4).forEach { cat ->
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(modifier = Modifier.size(56.dp).background(cat.color.copy(0.12f), CircleShape).then(if (cat.name == selectedCategory) Modifier.scale(1.1f) else Modifier).clickable { onCategorySelected(cat.name) }, contentAlignment = Alignment.Center) {
                                Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(cat.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun EditImagePreviewDialog(
    imageUri: Uri,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painter = rememberAsyncImagePainter(imageUri), contentDescription = "Receipt Preview", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(400.dp).padding(16.dp))
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(12.dp)) { Text("Close") }
            }
        }
    }
}
@Composable
fun EditSavingDialog() {
    Dialog(onDismissRequest = {}) {
        Card(shape = RoundedCornerShape(16.dp), elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Updating expense...")
            }
        }
    }
}