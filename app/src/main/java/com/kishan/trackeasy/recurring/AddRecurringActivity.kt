package com.kishan.trackeasy.recurring

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.data.CategoryRepository
import com.kishan.trackeasy.data.RecurringRepository
import com.kishan.trackeasy.models.CategoryDefaults
import com.kishan.trackeasy.models.CategoryType
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.CategoryViewModel
import com.kishan.trackeasy.viewmodel.CategoryViewModelFactory
import com.kishan.trackeasy.viewmodel.RecurringViewModel
import com.kishan.trackeasy.viewmodel.RecurringViewModelFactory
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.*

class AddRecurringActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val editId = intent.getStringExtra("RECURRING_ID")

        setContent {
            var settingsLoaded by remember { mutableStateOf(false) }
            var themeString by remember { mutableStateOf("light") }
            var walletColor by remember { mutableStateOf("#FF9800") }
            var userType by remember { mutableStateOf("normal") }
            var currency by remember { mutableStateOf("₹") }

            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    FirebaseFirestore.getInstance()
                        .collection("users").document(uid)
                        .addSnapshotListener { snap, e ->
                            if (e != null) { settingsLoaded = true; return@addSnapshotListener }
                            if (snap != null && snap.exists()) {
                                themeString = snap.getString("theme") ?: "light"
                                walletColor = snap.getString("walletColor") ?: "#FF9800"
                                userType = snap.getString("userType") ?: "normal"
                                currency = snap.getString("currency") ?: "₹"
                            }
                            settingsLoaded = true
                        }
                } else {
                    settingsLoaded = true
                }
            }

            val themeMode = when (themeString.lowercase()) {
                "dark" -> ThemeMode.DARK
                "amoled" -> ThemeMode.AMOLED
                else -> ThemeMode.LIGHT
            }

            TrackEasyTheme(themeMode = themeMode) {
                SideEffect {
                    @Suppress("DEPRECATION")
                    try {
                        val window = this@AddRecurringActivity.window
                        val navColor = if (themeMode == ThemeMode.DARK || themeMode == ThemeMode.AMOLED)
                            Color(0xFF000000) else Color(0xFFFFFFFF)
                        window.navigationBarColor = android.graphics.Color.argb(
                            255, (navColor.red * 255).toInt(),
                            (navColor.green * 255).toInt(), (navColor.blue * 255).toInt()
                        )
                        WindowInsetsControllerCompat(window, window.decorView)
                            .isAppearanceLightNavigationBars =
                            (navColor.red + navColor.green + navColor.blue) / 3f > 0.7f
                    } catch (_: Exception) {}
                }

                if (!settingsLoaded) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFFF9800))
                    }
                } else if (!userType.equals("pro", ignoreCase = true)) {
                    RecurringProUpsellScreen(
                        title = if (editId != null) "Edit Recurring" else "Add Recurring",
                        onBack = { finish() }
                    )
                } else {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
                    val repo = remember { RecurringRepository(uid) }
                    val factory = remember { RecurringViewModelFactory(repo, uid) }
                    val viewModel: RecurringViewModel =
                        ViewModelProvider(this@AddRecurringActivity, factory)[RecurringViewModel::class.java]

                    // Category ViewModel for custom categories
                    val catRepo = remember { CategoryRepository() }
                    val catFactory = remember { CategoryViewModelFactory(catRepo, uid, userType) }
                    val catViewModel: CategoryViewModel =
                        ViewModelProvider(this@AddRecurringActivity, catFactory)[CategoryViewModel::class.java]

                    LaunchedEffect(editId) {
                        if (editId != null) {
                            viewModel.loadForEdit(editId)
                        }
                    }

                    val accent = try {
                        Color(android.graphics.Color.parseColor(walletColor))
                    } catch (_: Exception) { Color(0xFFFF9800) }

                    AddRecurringForm(
                        viewModel = viewModel,
                        catViewModel = catViewModel,
                        accent = accent,
                        currency = currency,
                        isEditMode = editId != null,
                        isPro = userType.equals("pro", ignoreCase = true),
                        onBack = { finish() },
                        onSaved = { finish() }
                    )
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════
//  Premium Form
// ═══════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecurringForm(
    viewModel: RecurringViewModel,
    catViewModel: CategoryViewModel,
    accent: Color,
    currency: String,
    isEditMode: Boolean,
    isPro: Boolean,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val form = viewModel.formState
    val snackbarHostState = remember { SnackbarHostState() }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    // Fetch custom categories for pro users
    val customExpenseCats by catViewModel.expenseCategories.collectAsStateWithLifecycle()
    val customIncomeCats by catViewModel.incomeCategories.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(uiState.successMessage) {
        uiState.successMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    // Live preview
    val previewDates = remember(
        form.startDate, form.frequency, form.interval,
        form.selectedWeekdays, form.monthDay, form.endType,
        form.endAfterCount, form.endOnDate
    ) {
        viewModel.previewOccurrences()
    }

    var showDeleteDialog by remember { mutableStateOf(false) }

    // Surface colors for cards
    val cardBg = if (isDark) Color(0xFF1A1A1A) else Color(0xFFFAFAFA)


    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val maxContentWidth = if (maxWidth > 600.dp) 600.dp else maxWidth

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            if (isEditMode) "Edit Recurring" else "New Recurring",
                            fontWeight = FontWeight.Bold, fontSize = 20.sp
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (isEditMode) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { padding ->
            Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    Modifier
                        .width(maxContentWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Spacer(Modifier.height(4.dp))

                    // ═══════ TYPE TOGGLE ═══════
                    FormCard(bg = cardBg) {
                        SectionLabel("Transaction Type")
                        Spacer(Modifier.height(10.dp))
                        TypeToggle(
                            selected = form.type,
                            accent = accent,
                            isDark = isDark,
                            onSelect = { viewModel.updateForm { copy(type = it) } }
                        )
                    }

                    // ═══════ DETAILS ═══════
                    FormCard(bg = cardBg) {
                        SectionLabel("Details")
                        Spacer(Modifier.height(12.dp))

                        // Title
                        PremiumTextField(
                            value = form.title,
                            onValueChange = { if (it.length <= 50) viewModel.updateForm { copy(title = it) } },
                            placeholder = "e.g. Netflix, Rent, Salary",
                            leadingIcon = Icons.Outlined.Info,
                            accent = accent,
                            isDark = isDark
                        )

                        Spacer(Modifier.height(14.dp))

                        // Amount
                        PremiumTextField(
                            value = form.amount,
                            onValueChange = { viewModel.updateForm { copy(amount = it) } },
                            placeholder = "0.00",
                            leadingIcon = null,
                            leadingText = currency,
                            accent = accent,
                            isDark = isDark,
                            keyboardType = KeyboardType.Decimal
                        )

                        Spacer(Modifier.height(14.dp))

                        // Note
                        PremiumTextField(
                            value = form.note,
                            onValueChange = { if (it.length <= 120) viewModel.updateForm { copy(note = it) } },
                            placeholder = "Add a note (optional)",
                            leadingIcon = Icons.Outlined.Edit,
                            accent = accent,
                            isDark = isDark
                        )
                    }

                    // ═══════ CATEGORY ═══════
                    FormCard(bg = cardBg) {
                        SectionLabel("Category")
                        Spacer(Modifier.height(10.dp))
                        CategoryPicker(
                            selected = form.category,
                            type = form.type,
                            accent = accent,
                            isDark = isDark,
                            isPro = isPro,
                            customExpenseCats = customExpenseCats.map { it.name },
                            customIncomeCats = customIncomeCats.map { it.name },
                            onSelect = { viewModel.updateForm { copy(category = it) } }
                        )
                    }

                    // ═══════ SCHEDULE ═══════
                    FormCard(bg = cardBg) {
                        SectionLabel("📅 Schedule")
                        Spacer(Modifier.height(12.dp))

                        // Start date
                        DatePickerField(
                            label = "Start Date",
                            value = form.startDate,
                            accent = accent,
                            isDark = isDark,
                            onPicked = { viewModel.updateForm { copy(startDate = it) } }
                        )

                        Spacer(Modifier.height(14.dp))

                        // Time
                        TimePickerField(
                            label = "Time",
                            value = form.time,
                            accent = accent,
                            isDark = isDark,
                            onPicked = { viewModel.updateForm { copy(time = it) } }
                        )

                        Spacer(Modifier.height(14.dp))

                        // Frequency
                        Text("Frequency", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                        Spacer(Modifier.height(8.dp))
                        FrequencyChips(
                            selected = form.frequency,
                            accent = accent,
                            isDark = isDark,
                            onSelect = { viewModel.updateForm { copy(frequency = it) } }
                        )

                        Spacer(Modifier.height(14.dp))

                        // Interval
                        IntervalField(
                            interval = form.interval,
                            frequency = form.frequency,
                            accent = accent,
                            isDark = isDark,
                            onChange = { viewModel.updateForm { copy(interval = it) } }
                        )

                        // Weekly: weekday picker
                        AnimatedVisibility(
                            visible = form.frequency == "WEEKLY",
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column {
                                Spacer(Modifier.height(14.dp))
                                Text("Days of Week", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                                Spacer(Modifier.height(8.dp))
                                WeekdayPicker(
                                    selected = form.selectedWeekdays,
                                    accent = accent,
                                    isDark = isDark,
                                    onToggle = { day ->
                                        viewModel.updateForm {
                                            copy(selectedWeekdays = if (day in selectedWeekdays) selectedWeekdays - day else selectedWeekdays + day)
                                        }
                                    }
                                )
                            }
                        }

                        // Monthly: day picker
                        AnimatedVisibility(
                            visible = form.frequency == "MONTHLY",
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column {
                                Spacer(Modifier.height(14.dp))
                                MonthDayPicker(
                                    selected = form.monthDay,
                                    accent = accent,
                                    isDark = isDark,
                                    onChange = { viewModel.updateForm { copy(monthDay = it) } }
                                )
                            }
                        }
                    }

                    // ═══════ END RULE ═══════
                    FormCard(bg = cardBg) {
                        SectionLabel("🔚 End Rule")
                        Spacer(Modifier.height(10.dp))
                        EndRuleSection(
                            endType = form.endType,
                            endAfterCount = form.endAfterCount,
                            endOnDate = form.endOnDate,
                            accent = accent,
                            isDark = isDark,
                            onEndTypeChange = { viewModel.updateForm { copy(endType = it) } },
                            onEndCountChange = { viewModel.updateForm { copy(endAfterCount = it) } },
                            onEndDateChange = { viewModel.updateForm { copy(endOnDate = it) } }
                        )
                    }

                    // ═══════ PREVIEW ═══════
                    if (previewDates.isNotEmpty()) {
                        FormCard(bg = cardBg) {
                            SectionLabel("📆 Upcoming Occurrences")
                            Spacer(Modifier.height(10.dp))
                            PreviewCard(dates = previewDates, accent = accent, isDark = isDark)
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // ═══════ SAVE BUTTON ═══════
                    val context = LocalContext.current
                    Button(
                        onClick = { viewModel.saveRecurring(context, currency) { onSaved() } },
                        enabled = !uiState.isSaving && form.title.isNotBlank() && (form.amount.replace(",", "").toDoubleOrNull() ?: 0.0) > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = Color.White,
                            disabledContainerColor = accent.copy(alpha = 0.35f)
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                Modifier.size(22.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                if (isEditMode) "Update Recurring" else "Save Recurring",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    // Delete dialog
    if (showDeleteDialog && isEditMode) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Recurring?", fontWeight = FontWeight.Bold) },
            text = { Text("This will stop all future occurrences. Past transactions are not affected.") },
            containerColor = MaterialTheme.colorScheme.surface,
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRecurring(context, form.id) { onSaved() }
                    showDeleteDialog = false
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }
}

// ═══════════════════════════════════════════════════════════
//  Premium Form Components
// ═══════════════════════════════════════════════════════════

@Composable
private fun FormCard(bg: Color, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = bg,
        tonalElevation = 1.dp,
        shadowElevation = 0.dp
    ) {
        Column(Modifier.padding(20.dp)) {
            content()
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
    )
}

@Composable
private fun PremiumTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    leadingText: String? = null,
    accent: Color,
    isDark: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    val fieldBg = if (isDark) Color(0xFF222222) else Color(0xFFF5F5F5)

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(fieldBg)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    leadingIcon, contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = accent.copy(alpha = 0.7f)
                )
                Spacer(Modifier.width(12.dp))
            }
            if (leadingText != null) {
                Text(
                    leadingText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Spacer(Modifier.width(10.dp))
            }

            TextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(placeholder, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.weight(1f),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = accent
                )
            )
        }
    }
}

@Composable
private fun TypeToggle(selected: String, accent: Color, isDark: Boolean, onSelect: (String) -> Unit) {
    val bgColor = if (isDark) Color(0xFF222222) else Color(0xFFF0F0F0)

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        listOf("expense" to "💸 Expense", "income" to "💰 Income").forEach { (value, label) ->
            val isSelected = selected == value
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) accent
                        else Color.Transparent
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryPicker(
    selected: String,
    type: String,
    accent: Color,
    isDark: Boolean,
    isPro: Boolean,
    customExpenseCats: List<String>,
    customIncomeCats: List<String>,
    onSelect: (String) -> Unit
) {
    // Merge system defaults + pro custom categories
    val systemCategories = if (type == "income") {
        CategoryDefaults.defaultIncomes.map { it.name }
    } else {
        CategoryDefaults.defaultExpenses.map { it.name }
    }

    val customCategories = if (isPro) {
        if (type == "income") customIncomeCats else customExpenseCats
    } else {
        emptyList()
    }

    // Deduplicate: custom categories that aren't already in system
    val allCategories = systemCategories + customCategories.filter { custom ->
        systemCategories.none { it.equals(custom, ignoreCase = true) }
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        allCategories.forEach { cat ->
            val isSelected = selected.equals(cat, ignoreCase = true)
            val isCustom = customCategories.any { it.equals(cat, ignoreCase = true) }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(cat) },
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) accent.copy(alpha = 0.15f)
                else if (isDark) Color(0xFF222222) else Color(0xFFF0F0F0),
                tonalElevation = 0.dp
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isCustom) {
                        Text("✨ ", fontSize = 11.sp)
                    }
                    Text(
                        cat,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DatePickerField(
    label: String,
    value: String,
    accent: Color,
    isDark: Boolean,
    onPicked: (String) -> Unit
) {
    val context = LocalContext.current
    val displayText = try {
        val date = LocalDate.parse(value)
        date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))
    } catch (_: Exception) {
        value.ifBlank { "Select date" }
    }

    val fieldBg = if (isDark) Color(0xFF222222) else Color(0xFFF5F5F5)

    Surface(
        onClick = {
            val now = LocalDate.now()
            val initial = try { LocalDate.parse(value) } catch (_: Exception) { now }
            DatePickerDialog(
                context,
                { _, y, m, d ->
                    onPicked(LocalDate.of(y, m + 1, d).toString())
                },
                initial.year, initial.monthValue - 1, initial.dayOfMonth
            ).show()
        },
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(14.dp),
        color = fieldBg
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.CalendarToday,
                contentDescription = label,
                tint = accent.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(displayText, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun TimePickerField(
    label: String,
    value: String,
    accent: Color,
    isDark: Boolean,
    onPicked: (String) -> Unit
) {
    val context = LocalContext.current
    val parts = value.split(":")
    val initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 8
    val initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0

    val displayText = try {
        val time = java.time.LocalTime.parse(value)
        time.format(java.time.format.DateTimeFormatter.ofPattern("hh:mm a", java.util.Locale.getDefault()))
    } catch (_: Exception) {
        value.ifBlank { "Select time" }
    }

    val fieldBg = if (isDark) Color(0xFF222222) else Color(0xFFF5F5F5)

    Surface(
        onClick = {
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    onPicked(String.format(java.util.Locale.getDefault(), "%02d:%02d", hour, minute))
                },
                initialHour, initialMinute, false
            ).show()
        },
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(14.dp),
        color = fieldBg
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.Schedule,
                contentDescription = label,
                tint = accent.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(displayText, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun FrequencyChips(selected: String, accent: Color, isDark: Boolean, onSelect: (String) -> Unit) {
    val chipBg = if (isDark) Color(0xFF222222) else Color(0xFFF0F0F0)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY").forEach { freq ->
            val isSelected = selected == freq
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(freq) },
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) accent.copy(alpha = 0.15f) else chipBg
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        freq.lowercase().replaceFirstChar { it.uppercase() },
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }
            }
        }
    }
}

@Composable
private fun IntervalField(interval: String, frequency: String, accent: Color, isDark: Boolean, onChange: (String) -> Unit) {
    val unit = when (frequency) {
        "DAILY" -> "day(s)"
        "WEEKLY" -> "week(s)"
        "MONTHLY" -> "month(s)"
        "YEARLY" -> "year(s)"
        else -> "period(s)"
    }
    val fieldBg = if (isDark) Color(0xFF222222) else Color(0xFFF5F5F5)
    val textColor = MaterialTheme.colorScheme.onSurface

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Every", fontSize = 14.sp, fontWeight = FontWeight.Medium,
            color = textColor.copy(alpha = 0.6f))

        Box(
            modifier = Modifier
                .width(72.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(fieldBg),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = interval,
                onValueChange = { newValue ->
                    val filtered = newValue.filter { c -> c.isDigit() }.take(3)
                    onChange(filtered)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = textColor
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )
        }

        Text(unit, fontSize = 14.sp, color = textColor.copy(alpha = 0.55f))
    }
}

@Composable
private fun WeekdayPicker(selected: List<Int>, accent: Color, isDark: Boolean, onToggle: (Int) -> Unit) {
    val days = listOf(1 to "Mo", 2 to "Tu", 3 to "We", 4 to "Th", 5 to "Fr", 6 to "Sa", 7 to "Su")
    val unselectedBg = if (isDark) Color(0xFF222222) else Color(0xFFF0F0F0)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        days.forEach { (value, label) ->
            val isSelected = value in selected
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) accent.copy(alpha = 0.15f) else unselectedBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onToggle(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
private fun MonthDayPicker(selected: String, accent: Color, isDark: Boolean, onChange: (String) -> Unit) {
    val fieldBg = if (isDark) Color(0xFF222222) else Color(0xFFF5F5F5)
    val textColor = MaterialTheme.colorScheme.onSurface

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Day of month", fontSize = 13.sp, fontWeight = FontWeight.Medium,
            color = textColor.copy(alpha = 0.55f))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(fieldBg),
                contentAlignment = Alignment.Center
            ) {
                BasicTextField(
                    value = selected,
                    onValueChange = { newValue ->
                        val filtered = newValue.filter { c -> c.isDigit() }.take(2)
                        val num = filtered.toIntOrNull()
                        if (filtered.isEmpty() || (num != null && num in 1..31)) {
                            onChange(filtered)
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = textColor
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                )
            }

            Text(
                "of each month",
                fontSize = 14.sp,
                color = textColor.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun EndRuleSection(
    endType: String,
    endAfterCount: String,
    endOnDate: String?,
    accent: Color,
    isDark: Boolean,
    onEndTypeChange: (String) -> Unit,
    onEndCountChange: (String) -> Unit,
    onEndDateChange: (String) -> Unit
) {
    val chipBg = if (isDark) Color(0xFF222222) else Color(0xFFF0F0F0)
    val fieldBg = if (isDark) Color(0xFF222222) else Color(0xFFF5F5F5)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("never" to "♾️ Never", "after" to "🔢 After N", "onDate" to "📅 On Date").forEach { (value, label) ->
                val isSelected = endType == value
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onEndTypeChange(value) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) accent.copy(alpha = 0.15f) else chipBg
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = endType == "after",
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val textColor = MaterialTheme.colorScheme.onSurface
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("After", fontSize = 14.sp, color = textColor.copy(alpha = 0.6f))
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(fieldBg),
                    contentAlignment = Alignment.Center
                ) {
                    BasicTextField(
                        value = endAfterCount,
                        onValueChange = { newValue ->
                            val n = newValue.filter { c -> c.isDigit() }.take(3)
                            onEndCountChange(n)
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = textColor
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    )
                }
                Text("occurrences", fontSize = 14.sp, color = textColor.copy(alpha = 0.55f))
            }
        }

        AnimatedVisibility(
            visible = endType == "onDate",
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            DatePickerField(
                label = "End Date",
                value = endOnDate ?: "",
                accent = accent,
                isDark = isDark,
                onPicked = onEndDateChange
            )
        }
    }
}

@Composable
private fun PreviewCard(dates: List<LocalDate>, accent: Color, isDark: Boolean) {
    val previewBg = if (isDark) accent.copy(alpha = 0.08f) else accent.copy(alpha = 0.04f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = previewBg
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            dates.forEachIndexed { index, date ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Number badge
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${index + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        date.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.getDefault())),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
