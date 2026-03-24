//package com.kishan.trackeasy.recurring
//
//import android.app.DatePickerDialog
//import android.app.TimePickerDialog
//import android.content.Intent
//import android.net.Uri
//import android.os.Bundle
//import android.util.Log
//import android.widget.Toast
//import androidx.activity.ComponentActivity
//import androidx.activity.compose.setContent
//import androidx.activity.compose.rememberLauncherForActivityResult
//import androidx.activity.result.contract.ActivityResultContracts
//import androidx.compose.animation.core.Spring
//import androidx.compose.animation.core.animateFloatAsState
//import androidx.compose.animation.core.spring
//import androidx.compose.foundation.BorderStroke
//import androidx.compose.foundation.Image
//import androidx.compose.foundation.background
//import androidx.compose.foundation.clickable
//import androidx.compose.foundation.layout.*
//import androidx.compose.foundation.rememberScrollState
//import androidx.compose.foundation.shape.CircleShape
//import androidx.compose.foundation.shape.RoundedCornerShape
//import androidx.compose.foundation.text.KeyboardActions
//import androidx.compose.foundation.text.KeyboardOptions
//import androidx.compose.foundation.verticalScroll
//import androidx.compose.material.icons.Icons
//import androidx.compose.material.icons.automirrored.filled.ArrowBack
//import androidx.compose.material.icons.automirrored.filled.ReceiptLong
//import androidx.compose.material.icons.automirrored.filled.TrendingUp
//import androidx.compose.material.icons.filled.*
//import androidx.compose.material.icons.outlined.*
//import androidx.compose.material3.*
//import androidx.compose.runtime.*
//import androidx.compose.runtime.saveable.rememberSaveable
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.draw.scale
//import androidx.compose.ui.focus.FocusDirection
//import androidx.compose.ui.focus.FocusRequester
//import androidx.compose.ui.focus.focusRequester
//import androidx.compose.ui.graphics.Color
//import androidx.compose.ui.graphics.vector.ImageVector
//import androidx.compose.ui.layout.ContentScale
//import androidx.compose.ui.platform.LocalContext
//import androidx.compose.ui.platform.LocalFocusManager
//import androidx.compose.ui.platform.LocalSoftwareKeyboardController
//import androidx.compose.ui.text.font.FontWeight
//import androidx.compose.ui.text.input.ImeAction
//import androidx.compose.ui.text.input.KeyboardType
//import androidx.compose.ui.text.style.TextOverflow
//import androidx.compose.ui.unit.dp
//import androidx.compose.ui.unit.sp
//import androidx.compose.ui.window.Dialog
//import androidx.compose.ui.window.DialogProperties
//import coil.compose.rememberAsyncImagePainter
//import androidx.core.graphics.toColorInt
//import com.google.firebase.auth.FirebaseAuth
//import com.google.firebase.firestore.FieldValue
//import com.google.firebase.firestore.FirebaseFirestore
//import com.kishan.trackeasy.ui.theme.ThemeMode
//import com.kishan.trackeasy.ui.theme.TrackEasyTheme
//import kotlinx.coroutines.delay
//import kotlinx.coroutines.launch
//import kotlinx.coroutines.tasks.await
//import java.time.*
//import java.time.format.DateTimeFormatter
//import java.time.temporal.TemporalAdjusters
//import java.util.*
//
//import androidx.core.view.WindowCompat
//import androidx.core.view.WindowInsetsCompat
//import androidx.core.view.WindowInsetsControllerCompat
//
//// Public extra key so callers can reuse
//const val EXTRA_RECURRING_ID = "EXTRA_RECURRING_ID"
//
//object RecurringValidationLimits {
//    const val MAX_NOTE_LENGTH = 200
//}
//
///* (RecurringCategory, lists, RecurrRule, RecurrTemplate and RecurrEditRecurrenceUtils)
//   reuse the same data classes and utils you already have — you can keep them here or import from a shared file.
//   For brevity I'm reusing the implementations already present in your code base (assumed). */
//
//class AddRecurringActivity : ComponentActivity() {
//
//    override fun onCreate(savedInstanceState: Bundle?) {
//        super.onCreate(savedInstanceState)
//        WindowCompat.setDecorFitsSystemWindows(window, false)
//        try {
//            val controller = WindowInsetsControllerCompat(window, window.decorView)
//            controller.systemBarsBehavior =
//                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
//            controller.hide(WindowInsetsCompat.Type.navigationBars())
//        } catch (_: Exception) {
//        }
//
//        val editId = intent.getStringExtra(EXTRA_RECURRING_ID)
//
//        setContent {
//            var settingsLoaded by remember { mutableStateOf(false) }
//            var userTheme by remember { mutableStateOf("light") }
//            var currency by remember { mutableStateOf("₹") }
//            var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }
//
//            LaunchedEffect(Unit) {
//                try {
//                    val uid = FirebaseAuth.getInstance().currentUser?.uid
//                    val doc = uid?.let {
//                        FirebaseFirestore.getInstance().collection("users")
//                            .document(it).get().await()
//                    }
//                    if (doc != null && doc.exists()) {
//                        currency = doc.getString("currency") ?: currency
//                        userTheme = doc.getString("theme") ?: "light"
//                        doc.getString("walletColor")?.let { hex ->
//                            try {
//                                walletColor = Color(hex.toColorInt())
//                            } catch (_: Exception) {
//                            }
//                        }
//                    }
//                } catch (e: Exception) {
//                    Log.w("AddRecurringActivity", "Load settings failed: ${e.message}")
//                } finally {
//                    settingsLoaded = true
//                }
//            }
//
//            if (!settingsLoaded) {
//                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
//                    CircularProgressIndicator(color = walletColor)
//                }
//            } else {
//                TrackEasyTheme(themeMode = when (userTheme) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }) {
//                    RecurrEditScreen(
//                        currency = currency,
//                        walletColor = walletColor,
//                        editId = editId,
//                        onBack = { finish() },
//                        onSaved = { setResult(RESULT_OK); finish() },
//                        onDeleted = { setResult(RESULT_OK); finish() }
//                    )
//                }
//            }
//        }
//    }
//
//    override fun onDestroy() {
//        super.onDestroy()
//        try {
//            val controller = WindowInsetsControllerCompat(window, window.decorView)
//            controller.show(WindowInsetsCompat.Type.navigationBars())
//        } catch (_: Exception) {
//        }
//    }
//}
//
//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//fun RecurrEditScreen(
//    currency: String,
//    walletColor: Color,
//    editId: String?,
//    onBack: () -> Unit,
//    onSaved: () -> Unit,
//    onDeleted: () -> Unit
//) {
//    val context = LocalContext.current
//    val scope = rememberCoroutineScope()
//    val focusManager = LocalFocusManager.current
//    val keyboard = LocalSoftwareKeyboardController.current
//
//    val amountFocus = remember { FocusRequester() }
//    val noteFocus = remember { FocusRequester() }
//
//    // Mode: edit if editId provided
//    val isEditMode = !editId.isNullOrBlank()
//
//    // Form state (same as your previous form)
//    var type by rememberSaveable { mutableStateOf("expense") }
//    var title by rememberSaveable { mutableStateOf("") }
//    var amount by rememberSaveable { mutableStateOf("") }
//    var selectedCategory by rememberSaveable { mutableStateOf("") }
//    var note by rememberSaveable { mutableStateOf("") }
//    var dateIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
//    var dateDisplay by rememberSaveable { mutableStateOf("") }
//    var timeIso by rememberSaveable {
//        mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
//    }
//    var timeDisplay by rememberSaveable { mutableStateOf("") }
//    var receiptUri by remember { mutableStateOf<Uri?>(null) }
//    var receiptUrl by remember { mutableStateOf<String?>(null) } // if saved URL exists in doc
//    var showImagePreview by remember { mutableStateOf(false) }
//    var isSaving by remember { mutableStateOf(false) }
//    var showCategoryPicker by remember { mutableStateOf(false) }
//    var showDeleteConfirm by remember { mutableStateOf(false) }
//
//    var freq by rememberSaveable { mutableStateOf("MONTHLY") }
//    var interval by rememberSaveable { mutableStateOf(1) }
//    var selectedWeekdays by rememberSaveable { mutableStateOf(listOf<Int>()) }
//    var monthlyDayMode by rememberSaveable { mutableStateOf(true) }
//    var endType by rememberSaveable { mutableStateOf("never") }
//    var endAfterCount by rememberSaveable { mutableStateOf(12) }
//    var endOnDateIso by rememberSaveable { mutableStateOf<String?>(null) }
//    var preview by remember { mutableStateOf<List<ZonedDateTime>>(emptyList()) }
//
//    val allExpenseCats: List<RecurringCategory> = recurringExpenseCategories
//    val allIncomeCats: List<RecurringCategory> = recurringIncomeCategories
//    val displayedCats: List<RecurringCategory> =
//        if (type == "expense") allExpenseCats else allIncomeCats
//
//    // Load existing recurring for edit
//    LaunchedEffect(editId) {
//        if (isEditMode) {
//            try {
//                val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return@LaunchedEffect
//                val doc = FirebaseFirestore.getInstance()
//                    .collection("users").document(uid)
//                    .collection("recurrings").document(editId!!).get().await()
//                if (doc.exists()) {
//                    title = doc.getString("title") ?: ""
//                    amount = (doc.getDouble("amount") ?: doc.getLong("amount")?.toDouble() ?: 0.0).toString()
//                    type = doc.getString("type") ?: "expense"
//                    selectedCategory = doc.getString("category") ?: displayedCats.firstOrNull()?.name ?: ""
//                    note = doc.getString("note") ?: ""
//                    dateIso = doc.getString("recurringStartDate") ?: dateIso
//                    timeIso = doc.getString("recurringTime") ?: timeIso
//                    freq = doc.getString("recurringFrequency") ?: freq
//                    interval = (doc.getLong("recurringInterval") ?: 1L).toInt()
//                    selectedWeekdays = (doc.get("recurringWeekdays") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() } ?: emptyList()
//                    monthlyDayMode = (doc.get("recurringMonthDays") as? List<*>)?.isNotEmpty() ?: monthlyDayMode
//                    endType = doc.getString("recurringEndType") ?: "never"
//                    endAfterCount = (doc.getLong("recurringEndCount") ?: 12L).toInt()
//                    endOnDateIso = doc.getString("recurringEndDate")
//                    receiptUrl = doc.getString("receiptUrl")
//                }
//            } catch (e: Exception) {
//                Log.e("RecurrEditScreen", "Failed to load for edit: ${e.message}", e)
//            }
//        } else {
//            // create-mode defaults
//            val cal = Calendar.getInstance()
//            dateDisplay = java.text.SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
//            timeDisplay = java.text.SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
//            if (displayedCats.isNotEmpty()) selectedCategory = displayedCats.first().name
//        }
//    }
//
//    LaunchedEffect(
//        dateIso,
//        timeIso,
//        freq,
//        interval,
//        selectedWeekdays,
//        endType,
//        endAfterCount,
//        endOnDateIso
//    ) {
//        scope.launch {
//            val byWeekdays =
//                if (freq == "WEEKLY") selectedWeekdays.mapNotNull { value -> try { DayOfWeek.of(value) } catch (_: Exception) { null } } else emptyList()
//            val rule = RecurrEditRecurrenceUtils.Rule(
//                freq = freq,
//                interval = interval,
//                byWeekdays = byWeekdays,
//                byMonthDays = if (freq == "MONTHLY" && monthlyDayMode)
//                    listOf(LocalDate.parse(dateIso).dayOfMonth) else emptyList(),
//                count = if (endType == "after") endAfterCount else null,
//                until = endOnDateIso?.let { LocalDate.parse(it) }
//            )
//            try {
//                preview = RecurrEditRecurrenceUtils.nextOccurrences(
//                    startDateIso = dateIso,
//                    timeOfDayIso = timeIso,
//                    zoneIdStr = ZoneId.systemDefault().id,
//                    rule = rule,
//                    maxResults = 6
//                )
//            } catch (e: Exception) {
//                preview = emptyList()
//                Log.w("RecurrEditPreview", e.message ?: "error")
//            }
//        }
//    }
//
//    val imagePicker =
//        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> receiptUri = uri }
//
//    Scaffold(topBar = {
//        TopAppBar(
//            title = { Text(if (type == "expense") if (isEditMode) "Edit Recurring Expense" else "Add Recurring Expense" else if (isEditMode) "Edit Recurring Income" else "Add Recurring Income") },
//            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
//            actions = {
//                if (isEditMode) {
//                    IconButton(onClick = { showDeleteConfirm = true }) {
//                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
//                    }
//                }
//            }
//        )
//    }) { padding ->
//        Column(
//            modifier = Modifier
//                .fillMaxSize()
//                .verticalScroll(rememberScrollState())
//                .background(MaterialTheme.colorScheme.background)
//                .padding(padding)
//                .padding(horizontal = 16.dp, vertical = 12.dp)
//        ) {
//            Spacer(Modifier.height(6.dp))
//
//            // TYPE toggle + frequency label (same as before)
//            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
//                RecurrEditSegmentedToggle(options = listOf("Expense", "Income"), selected = if (type == "expense") "Expense" else "Income") { selectedLabel: String ->
//                    type = if (selectedLabel == "Expense") "expense" else "income"
//                    selectedCategory = if (type == "expense") recurringExpenseCategories.firstOrNull()?.name ?: "" else recurringIncomeCategories.firstOrNull()?.name ?: ""
//                }
//                Text(text = freq.lowercase(Locale.getDefault()).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
//            }
//
//            Spacer(Modifier.height(12.dp))
//
//            // Amount card (same)
//            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = walletColor.copy(alpha = 0.06f))) {
//                Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.Start) {
//                    Text("Amount", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
//                    Spacer(Modifier.height(8.dp))
//                    Row(verticalAlignment = Alignment.CenterVertically) {
//                        Text(currency, style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold), color = walletColor)
//                        Spacer(Modifier.width(8.dp))
//                        OutlinedTextField(value = amount, onValueChange = {
//                            if (it.isEmpty() || it.matches(Regex("^\\d{0,9}(\\.\\d{0,2})?$"))) amount = it
//                        }, placeholder = { Text("0.00", style = MaterialTheme.typography.displayMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))) }, textStyle = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }), singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent), modifier = Modifier.fillMaxWidth().focusRequester(amountFocus))
//                    }
//                }
//            }
//
//            Spacer(Modifier.height(12.dp))
//
//            // Title
//            OutlinedTextField(value = title, onValueChange = { if (it.length <= 60) title = it }, label = { Text("Title (required)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), isError = title.isBlank(), supportingText = { if (title.isBlank()) Text("Title is required", color = MaterialTheme.colorScheme.error) else null })
//
//            Spacer(Modifier.height(12.dp))
//
//            // Category card
//            Card(modifier = Modifier.fillMaxWidth().clickable { showCategoryPicker = true }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
//                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
//                    Row(verticalAlignment = Alignment.CenterVertically) {
//                        val cat: RecurringCategory? = (if (type == "expense") recurringExpenseCategories else recurringIncomeCategories).find { it.name == selectedCategory } ?: (if (type == "expense") recurringExpenseCategories.firstOrNull() else recurringIncomeCategories.firstOrNull())
//                        if (cat != null) {
//                            Box(modifier = Modifier.size(44.dp).background(cat.color.copy(alpha = 0.16f), shape = CircleShape), contentAlignment = Alignment.Center) { Icon(cat.icon, null, tint = cat.color) }
//                            Spacer(Modifier.width(12.dp))
//                            Column {
//                                Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
//                                Text(cat.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
//                            }
//                        } else {
//                            Text("Pick category", style = MaterialTheme.typography.titleMedium)
//                        }
//                    }
//                    Icon(Icons.Default.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
//                }
//            }
//
//            Spacer(Modifier.height(12.dp))
//
//            // Details Section (date/time/note)
//            RecurrEditDetailsSection(date = dateDisplay.ifEmpty { LocalDate.parse(dateIso).format(DateTimeFormatter.ofPattern("dd MMM yyyy")) }, time = timeDisplay.ifEmpty { LocalTime.parse(timeIso).format(DateTimeFormatter.ofPattern("hh:mm a")) }, note = note, onDateClick = {
//                val cal = Calendar.getInstance()
//                DatePickerDialog(context, { _, y, m, d ->
//                    val ld = LocalDate.of(y, m + 1, d)
//                    dateIso = ld.toString()
//                    dateDisplay = java.text.SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(java.util.GregorianCalendar(y, m, d).time)
//                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
//            }, onTimeClick = {
//                val cal = Calendar.getInstance()
//                TimePickerDialog(context, { _, h, min ->
//                    val lt = LocalTime.of(h, min)
//                    timeIso = lt.format(DateTimeFormatter.ofPattern("HH:mm"))
//                    timeDisplay = java.text.SimpleDateFormat("hh:mm a", Locale.getDefault()).format(java.util.GregorianCalendar().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min) }.time)
//                }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), false).show()
//            }, onNoteChange = { if (it.length <= RecurringValidationLimits.MAX_NOTE_LENGTH) note = it }, noteFocusRequester = noteFocus, onDone = { keyboard?.hide(); focusManager.clearFocus(true) })
//
//            Spacer(Modifier.height(12.dp))
//
//            // Receipt: shown only in EDIT mode (create mode hides upload)
//            if (isEditMode) {
//                RecurrEditReceiptSection(receiptUri = receiptUri, onAddReceipt = { imagePicker.launch("image/*") }, onViewReceipt = { showImagePreview = true }, onRemoveReceipt = { receiptUri = null; receiptUrl = null })
//                // if there's a receiptUrl but no local uri, we can show preview from URL by passing an Uri.parse(receiptUrl)
//            }
//
//            Spacer(Modifier.height(14.dp))
//
//            // Recurrence controls (unchanged)
//            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f))) {
//                Column(modifier = Modifier.padding(14.dp)) {
//                    Text("Repeat", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
//                    Spacer(Modifier.height(8.dp))
//                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
//                        listOf("Daily", "Weekly", "Monthly", "Yearly").forEach { label ->
//                            val selected = label.uppercase(Locale.getDefault()) == freq
//                            FilterChip(selected = selected, onClick = { freq = label.uppercase(Locale.getDefault()) }, label = { Text(label) }, modifier = Modifier.height(40.dp))
//                        }
//                    }
//                    Spacer(Modifier.height(12.dp))
//
//                    Row(verticalAlignment = Alignment.CenterVertically) {
//                        Text("Every", style = MaterialTheme.typography.bodyLarge)
//                        Spacer(Modifier.width(8.dp))
//                        OutlinedTextField(value = interval.toString(), onValueChange = { s -> val n = s.toIntOrNull(); if (n != null && n >= 1) interval = n }, singleLine = true, modifier = Modifier.width(88.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
//                        Spacer(Modifier.width(8.dp))
//                        Text(when (freq) { "DAILY" -> "day(s)"; "WEEKLY" -> "week(s)"; "MONTHLY" -> "month(s)"; "YEARLY" -> "year(s)"; else -> "units" }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
//                    }
//
//                    if (freq == "WEEKLY") {
//                        Spacer(Modifier.height(8.dp))
//                        Text("On days", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
//                        Spacer(Modifier.height(8.dp))
//                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
//                            val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
//                            days.forEachIndexed { idx, s ->
//                                val value = idx + 1
//                                val sel = selectedWeekdays.contains(value)
//                                FilterChip(selected = sel, onClick = { selectedWeekdays = if (sel) selectedWeekdays - value else selectedWeekdays + value }, label = { Text(s) })
//                            }
//                        }
//                    }
//
//                    Spacer(Modifier.height(12.dp))
//                    Text("End", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
//                    Spacer(Modifier.height(8.dp))
//                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
//                        RadioButton(selected = endType == "never", onClick = { endType = "never" })
//                        Text("Never", modifier = Modifier.clickable { endType = "never" }.padding(8.dp))
//                        RadioButton(selected = endType == "after", onClick = { endType = "after" })
//                        Text("After", modifier = Modifier.clickable { endType = "after" }.padding(8.dp))
//                        if (endType == "after") {
//                            OutlinedTextField(value = endAfterCount.toString(), onValueChange = { s -> val n = s.toIntOrNull(); if (n != null && n >= 1) endAfterCount = n }, singleLine = true, modifier = Modifier.width(90.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
//                            Text("occurrences", modifier = Modifier.padding(start = 8.dp))
//                        }
//                        RadioButton(selected = endType == "onDate", onClick = { endType = "onDate" })
//                        Text("On date", modifier = Modifier.clickable { endType = "onDate" }.padding(8.dp))
//                        if (endType == "onDate") {
//                            OutlinedTextField(value = endOnDateIso ?: "", onValueChange = {}, readOnly = true, modifier = Modifier.width(140.dp))
//                            Button(onClick = {
//                                val cal = Calendar.getInstance()
//                                DatePickerDialog(context, { _, y, m, d -> val ld = LocalDate.of(y, m + 1, d); endOnDateIso = ld.toString() }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
//                            }) { Text("Pick") }
//                        }
//                    }
//                }
//            }
//
//            Spacer(Modifier.height(16.dp))
//
//            // Preview card unchanged
//            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.12f))) {
//                Column(modifier = Modifier.padding(12.dp)) {
//                    Text("Upcoming", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
//                    Spacer(Modifier.height(8.dp))
//                    if (preview.isEmpty()) Text("No preview available", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
//                    else preview.forEach { zdt ->
//                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
//                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = walletColor)
//                            Spacer(Modifier.width(12.dp))
//                            Text(zdt.format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")), style = MaterialTheme.typography.bodyMedium)
//                        }
//                    }
//                }
//            }
//
//            Spacer(Modifier.height(18.dp))
//
//            // Save button (create or update)
//            RecurrEditSaveButton(onClick = {
//                val cleanAmount = amount.replace(",", "").toDoubleOrNull()
//                when {
//                    title.isBlank() -> Toast.makeText(context, "Please enter a title", Toast.LENGTH_SHORT).show()
//                    cleanAmount == null -> Toast.makeText(context, "Enter a valid amount", Toast.LENGTH_SHORT).show()
//                    cleanAmount <= 0.0 -> Toast.makeText(context, "Amount must be > 0", Toast.LENGTH_SHORT).show()
//                    else -> {
//                        scope.launch {
//                            isSaving = true
//                            try {
//                                val uid = FirebaseAuth.getInstance().currentUser?.uid ?: run {
//                                    Toast.makeText(context, "Sign in required", Toast.LENGTH_SHORT).show()
//                                    isSaving = false
//                                    return@launch
//                                }
//
//                                val firestore = FirebaseFirestore.getInstance()
//                                val id = if (isEditMode) editId!! else firestore.collection("users").document(uid).collection("recurrings").document().id
//
//                                val templateMap = hashMapOf<String, Any?>(
//                                    "id" to id,
//                                    "ownerId" to uid,
//                                    "userId" to uid,
//                                    "type" to type,
//                                    "title" to title,
//                                    "amount" to cleanAmount,
//                                    "currency" to currency,
//                                    "category" to selectedCategory,
//                                    "note" to note,
//                                    "isRecurring" to true,
//                                    "recurringType" to type,
//                                    "recurringStartDate" to dateIso,
//                                    "recurringTime" to timeIso,
//                                    "recurringFrequency" to freq,
//                                    "recurringInterval" to interval,
//                                    "recurringWeekdays" to selectedWeekdays.sorted(),
//                                    "recurringMonthDays" to if (freq == "MONTHLY" && monthlyDayMode) listOf(LocalDate.parse(dateIso).dayOfMonth) else emptyList<Int>(),
//                                    "recurringEndType" to endType,
//                                    "recurringEndCount" to if (endType == "after") endAfterCount else null,
//                                    "recurringEndDate" to endOnDateIso,
//                                    "timezone" to ZoneId.systemDefault().id,
//                                    "status" to "active",
//                                    "createdAt" to FieldValue.serverTimestamp()
//                                ).filterValues { it != null }
//
//                                val ref = firestore.collection("users").document(uid).collection("recurrings").document(id)
//                                ref.set(templateMap).await()
//
//                                Toast.makeText(context, if (isEditMode) "Updated" else "Saved", Toast.LENGTH_SHORT).show()
//                                delay(180)
//                                onSaved()
//                            } catch (e: Exception) {
//                                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
//                                Log.e("RecurrEditSave", "err", e)
//                            } finally {
//                                isSaving = false
//                            }
//                        }
//                    }
//                }
//            }, enabled = amount.isNotEmpty() && !isSaving, walletColor = walletColor)
//
//            Spacer(Modifier.height(24.dp))
//        }
//
//        // Category picker
//        if (showCategoryPicker) {
//            CategoryPickerDialog(cats = if (type == "expense") recurringExpenseCategories else recurringIncomeCategories, selected = selectedCategory, onSelect = {
//                selectedCategory = it
//                showCategoryPicker = false
//            }, onDismiss = { showCategoryPicker = false })
//        }
//
//        // Image preview dialog
//        if ((receiptUri != null || receiptUrl != null) && showImagePreview) {
//            val uriToShow = receiptUri ?: receiptUrl?.let { Uri.parse(it) }
//            if (uriToShow != null) {
//                RecurrEditImagePreviewDialog(imageUri = uriToShow, onDismiss = { showImagePreview = false })
//            }
//        }
//
//        // Delete confirmation (edit-mode only)
//        if (showDeleteConfirm && isEditMode) {
//            AlertDialog(
//                onDismissRequest = { showDeleteConfirm = false },
//                title = { Text("Delete recurring?") },
//                text = { Text("This will permanently delete the recurring template.") },
//                confirmButton = {
//                    TextButton(onClick = {
//                        showDeleteConfirm = false
//                        // Delete
//                        scope.launch {
//                            try {
//                                val uid = FirebaseAuth.getInstance().currentUser?.uid ?: run { Toast.makeText(context, "Sign in required", Toast.LENGTH_SHORT).show(); return@launch }
//                                FirebaseFirestore.getInstance().collection("users").document(uid).collection("recurrings").document(editId!!).delete().await()
//                                Toast.makeText(context, "Deleted", Toast.LENGTH_SHORT).show()
//                                onDeleted()
//                            } catch (e: Exception) {
//                                Toast.makeText(context, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
//                                Log.e("RecurrEditDelete", "err", e)
//                            }
//                        }
//                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
//                },
//                dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
//            )
//        }
//
//        if (isSaving) {
//            RecurrEditSavingDialog()
//        }
//    }
//}
