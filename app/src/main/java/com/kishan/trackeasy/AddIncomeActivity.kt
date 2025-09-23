package com.kishan.trackeasy

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

/* ---------------- DATA ---------------- */
data class IncomeCategory(
    val name: String,
    val icon: ImageVector,
    val color: Color
)

val incomeCategories = listOf(
    IncomeCategory("Salary", Icons.Default.Work, Color(0xFF4CAF50)),
    IncomeCategory("Freelance", Icons.Default.Computer, Color(0xFF2196F3)),
    IncomeCategory("Gift", Icons.Default.CardGiftcard, Color(0xFFFFC107)),
    IncomeCategory("Bonus", Icons.Default.Star, Color(0xFF673AB7)),
    IncomeCategory("Passive Income", Icons.AutoMirrored.Filled.TrendingUp, Color(0xFF009688)),
    IncomeCategory("Other", Icons.Default.MoreHoriz, Color(0xFF9E9E9E))
)

/* ---------------- Validation Limits (shared) ---------------- */
object IncomeValidationLimits {
    const val MAX_AMOUNT = 9_999_999.99
    const val MIN_AMOUNT = 0.01
    const val MAX_SOURCE_LENGTH = 30
    const val MAX_NOTE_LENGTH = 200
}

/* ---------------- Activity ---------------- */
class AddIncomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Let Compose handle window insets
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Try to hide the system navigation bar while this Activity is visible.
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("AddIncomeActivity", "Could not hide navigation bar: ${e.message}")
        }

        val userPreferences = UserPreferences(this)

        setContent {
            var settingsLoaded by remember { mutableStateOf(false) }
            var isDark by remember { mutableStateOf(false) }
            var currency by remember { mutableStateOf("₹") }
            var walletColor by remember { mutableStateOf(Color(0xFF4CAF50)) }

            val activity = this@AddIncomeActivity

            // Fetch local settings for currency and wallet color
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
                            Log.e("AddIncomeActivity", "Invalid color hex: $colorHex", e)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("AddIncomeActivity", "Settings load failed", e)
                    val settings = userPreferences.getUserSettings()
                    currency = settings.preferredCurrency ?: "₹"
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
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                TrackEasyTheme(
                    themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT,
                    content = {
                        AddIncomeScreen(
                            currency = currency,
                            walletColor = walletColor,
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
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Restore the system navigation bar when leaving this Activity
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("AddIncomeActivity", "Could not restore navigation bar: ${e.message}")
        }
    }
}

/* ---------------- UI ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddIncomeScreen(
    currency: String,
    walletColor: Color,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Focus requesters for keyboard "Next" behaviour
    val amountFocusRequester = remember { FocusRequester() }
    val sourceFocusRequester = remember { FocusRequester() }
    val noteFocusRequester = remember { FocusRequester() }

    var amount by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("Salary") }
    var source by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val cal = Calendar.getInstance()
        date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    fun validateAndSave() {
        keyboardController?.hide()
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Toast.makeText(context, "Please sign in", Toast.LENGTH_SHORT).show()
            return
        }

        val cleanAmount = amount.replace(",", "").toDoubleOrNull()
        when {
            cleanAmount == null -> {
                Toast.makeText(context, "Enter a valid amount", Toast.LENGTH_SHORT).show()
                return
            }
            cleanAmount <= 0.0 -> {
                Toast.makeText(context, "Amount must be greater than 0", Toast.LENGTH_SHORT).show()
                return
            }
            cleanAmount < IncomeValidationLimits.MIN_AMOUNT -> {
                Toast.makeText(context, "Amount is too small", Toast.LENGTH_SHORT).show()
                return
            }
            cleanAmount > IncomeValidationLimits.MAX_AMOUNT -> {
                Toast.makeText(context, "Amount exceeds maximum allowed", Toast.LENGTH_SHORT).show()
                return
            }
            source.trim().isEmpty() -> {
                Toast.makeText(context, "Please enter a source", Toast.LENGTH_SHORT).show()
                return
            }
            source.trim().length > IncomeValidationLimits.MAX_SOURCE_LENGTH -> {
                Toast.makeText(context, "Source is too long (max ${IncomeValidationLimits.MAX_SOURCE_LENGTH})", Toast.LENGTH_SHORT).show()
                return
            }
            note.length > IncomeValidationLimits.MAX_NOTE_LENGTH -> {
                Toast.makeText(context, "Note is too long", Toast.LENGTH_SHORT).show()
                return
            }
        }

        // Construct income document with ownerId and createdAt (Timestamp)
        val income = hashMapOf<String, Any>(
            "ownerId" to uid,
            "amount" to cleanAmount,
            "currency" to currency,
            "category" to selectedCategory,
            "source" to source.trim().take(IncomeValidationLimits.MAX_SOURCE_LENGTH),
            "note" to note.trim().take(IncomeValidationLimits.MAX_NOTE_LENGTH),
            "date" to date,
            "createdAt" to Timestamp.now()
        )

        scope.launch {
            isSaving = true
            try {
                FirebaseFirestore.getInstance()
                    .collection("users").document(uid)
                    .collection("incomes")
                    .add(income)
                    .await()

                Toast.makeText(context, "Income saved", Toast.LENGTH_SHORT).show()
                onSaved()
            } catch (e: Exception) {
                Log.e("AddIncome", "Save failed: ${e.message}", e)
                Toast.makeText(context, "Failed to save: ${e.message ?: "unknown error"}", Toast.LENGTH_LONG).show()
            } finally {
                isSaving = false
            }
        }
    }

    Scaffold(
        topBar = { IncomeTopBar(onBack = onBack) }
        // bottomBar intentionally removed (in-app navigation removed here)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            AmountInputSectionIncome(
                amount = amount,
                currency = currency,
                onAmountChange = { new ->
                    if (new.isEmpty() || new.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) amount = new
                },
                walletColor = walletColor,
                focusManager = focusManager,
                amountFocusRequester = amountFocusRequester,
                onNext = { sourceFocusRequester.requestFocus() }
            )

            CategorySectionIncome(
                selectedCategory = selectedCategory,
                onCategoryClick = { showCategoryPicker = true }
            )

            DetailsSectionIncome(
                date = date,
                source = source,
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
                onSourceChange = { if (it.length <= IncomeValidationLimits.MAX_SOURCE_LENGTH) source = it },
                onNoteChange = { if (it.length <= IncomeValidationLimits.MAX_NOTE_LENGTH) note = it },
                sourceFocusRequester = sourceFocusRequester,
                noteFocusRequester = noteFocusRequester,
                onDone = {
                    keyboardController?.hide()
                    focusManager.clearFocus(true)
                }
            )

            SaveButtonIncome(
                onClick = { validateAndSave() },
                enabled = amount.isNotEmpty() && !isSaving,
                walletColor = walletColor
            )
        }

        if (showCategoryPicker) {
            CategoryPickerDialogIncome(
                selectedCategory = selectedCategory,
                onCategorySelected = {
                    selectedCategory = it
                    showCategoryPicker = false
                },
                onDismiss = { showCategoryPicker = false }
            )
        }

        if (isSaving) {
            Dialog(onDismissRequest = {}) {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Saving income...")
                    }
                }
            }
        }
    }
}

/* ---------------- COMPONENTS ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomeTopBar(onBack: () -> Unit) {
    TopAppBar(
        title = { Text("Add Income", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.shadow(4.dp)
    )
}

@Composable
fun AmountInputSectionIncome(
    amount: String,
    currency: String,
    onAmountChange: (String) -> Unit,
    walletColor: Color,
    focusManager: androidx.compose.ui.focus.FocusManager,
    amountFocusRequester: FocusRequester,
    onNext: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = walletColor.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Enter Amount", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(currency, style = MaterialTheme.typography.displaySmall, color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = onAmountChange,
                    placeholder = { Text("0.00", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)) },
                    textStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { onNext() }),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent),
                    modifier = Modifier.width(200.dp).focusRequester(amountFocusRequester)
                )
            }
        }
    }
}

@Composable
fun CategorySectionIncome(selectedCategory: String, onCategoryClick: () -> Unit) {
    val category = incomeCategories.find { it.name == selectedCategory } ?: incomeCategories[0]
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable { onCategoryClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp).background(category.color.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(imageVector = category.icon, contentDescription = null, tint = category.color, modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(category.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Change", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun DetailsSectionIncome(
    date: String,
    source: String,
    note: String,
    onDateClick: () -> Unit,
    onSourceChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    sourceFocusRequester: FocusRequester,
    noteFocusRequester: FocusRequester,
    onDone: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onDateClick() },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(date, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = source,
                onValueChange = onSourceChange,
                label = { Text("Source (e.g., Client, Company)") },
                leadingIcon = { Icon(Icons.Default.Work, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(sourceFocusRequester),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { noteFocusRequester.requestFocus() })
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                label = { Text("Add note (optional)") },
                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                supportingText = { Text("${note.length}/${IncomeValidationLimits.MAX_NOTE_LENGTH}") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(noteFocusRequester),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() })
            )
        }
    }
}

@Composable
fun SaveButtonIncome(onClick: () -> Unit, enabled: Boolean, walletColor: Color) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (isPressed) 0.95f else 1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "button_scale")

    Button(
        onClick = { isPressed = true; onClick(); isPressed = false },
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = walletColor, disabledContainerColor = walletColor.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .scale(scale),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text("Save Income", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = Color.White), modifier = Modifier.padding(vertical = 8.dp))
    }
}

@Composable
fun CategoryPickerDialogIncome(selectedCategory: String, onCategorySelected: (String) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(modifier = Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Choose Category", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(32.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    incomeCategories.take(3).forEach { cat ->
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(cat.color.copy(alpha = 0.12f), CircleShape)
                                    .then(if (cat.name == selectedCategory) Modifier.scale(1.1f) else Modifier)
                                    .clickable { onCategorySelected(cat.name) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(cat.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    incomeCategories.drop(3).forEach { cat ->
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(cat.color.copy(alpha = 0.12f), CircleShape)
                                    .then(if (cat.name == selectedCategory) Modifier.scale(1.1f) else Modifier)
                                    .clickable { onCategorySelected(cat.name) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(cat.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
