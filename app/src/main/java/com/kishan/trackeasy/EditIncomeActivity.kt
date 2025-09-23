package com.kishan.trackeasy

import android.app.DatePickerDialog
import android.content.Intent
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.toColorInt
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

class EditIncomeActivity : ComponentActivity() {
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
                        } catch (e: IllegalArgumentException) {
                            Log.e("EditIncomeActivity", "Invalid wallet color hex: $colorHex", e)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("EditIncomeActivity", "Settings load failed", e)
                    currency = userPreferences.getUserSettings().preferredCurrency ?: "₹"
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
                        EditIncomeScreen(
                            transaction = transaction,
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
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditIncomeScreen(
    transaction: Transaction,
    currency: String,
    walletColor: Color,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // FocusRequesters for Next navigation
    val sourceFocusRequester = remember { FocusRequester() }
    val noteFocusRequester = remember { FocusRequester() }

    var amount by rememberSaveable { mutableStateOf("%.2f".format(transaction.amount)) }
    var selectedCategory by rememberSaveable { mutableStateOf(transaction.category) }
    var source by rememberSaveable { mutableStateOf(transaction.source.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(transaction.note) }
    // keep date as string same as AddIncome
    var date by rememberSaveable { mutableStateOf(transaction.date) }
    var isSaving by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    // Keep original source and original fields to compare
    val originalSource = transaction.source.orEmpty()

    fun validateAndSave() {
        keyboardController?.hide()
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Toast.makeText(context, "Please sign in", Toast.LENGTH_SHORT).show()
            return
        }

        // debug uid/doc for troubleshooting permissions
        //Toast.makeText(context, "DEBUG saving as uid=$uid doc=${transaction.id}", Toast.LENGTH_LONG).show()
        Log.d("EditIncome", "Saving income id=${transaction.id} as uid=$uid")

        val cleanAmount = amount.replace(",", "").toDoubleOrNull()
        if (cleanAmount == null || cleanAmount <= 0 || cleanAmount > ValidationLimits.MAX_AMOUNT) {
            Toast.makeText(context, "Invalid amount", Toast.LENGTH_SHORT).show()
            return
        }

        // 'source' may be disallowed by rules for update — keep it only in UI
        if (source.trim().isEmpty()) {
            Toast.makeText(context, "Enter source", Toast.LENGTH_SHORT).show()
            return
        }

        // Build update map with ONLY allowed fields (matching your rules and AddIncome shape)
        // Include ownerId to satisfy your rules that expect it on update.
        val updateMap = mutableMapOf<String, Any>(
            "amount" to cleanAmount,
            "category" to selectedCategory,
            "note" to note.trim().take(ValidationLimits.MAX_NOTE_LENGTH),
            "date" to date,
            "ownerId" to uid
        )

        scope.launch {
            isSaving = true
            try {
                val incomeRef = FirebaseFirestore.getInstance()
                    .collection("users").document(uid)
                    .collection("incomes").document(transaction.id)

                // If the source value changed compared to original, tell the user (rules may disallow)
                if (source != originalSource) {
                    Toast.makeText(context, "Note: 'Source' cannot be updated due to security rules. Change rules or create a new entry.", Toast.LENGTH_LONG).show()
                    Log.w("EditIncome", "User attempted to change 'source' but rules disallow it. Original='$originalSource' New='$source'")
                }

                // Attempt update (Firestore rules will enforce)
                incomeRef.update(updateMap).await()

                Toast.makeText(context, "Income updated", Toast.LENGTH_SHORT).show()
                onSaved()
            } catch (e: Exception) {
                Log.e("EditIncome", "Failed to update income", e)
                val msg = e.message ?: "Unknown error"
                Toast.makeText(context, "Failed to update: $msg", Toast.LENGTH_LONG).show()
            } finally {
                isSaving = false
            }
        }
    }

    // NOTE: bottomBar removed here (no AppNavigationBar), and removed navigationBarsPadding
    Scaffold(
        topBar = { EditIncomeTopBar(onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            EditAmountInputSectionIncome(
                amount = amount,
                currency = currency,
                onAmountChange = { new ->
                    // allow empty for quick editing; enforce format
                    if (new.isEmpty() || new.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) {
                        amount = new
                    }
                },
                walletColor = walletColor,
                focusManager = focusManager
            )

            EditCategorySectionIncome(
                selectedCategory = selectedCategory,
                onCategoryClick = { showCategoryPicker = true }
            )

            EditDetailsSectionIncome(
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
                onSourceChange = {
                    // allow change in UI only — may not be written if rules disallow
                    if (it.length <= 30) source = it
                },
                onNoteChange = { if (it.length <= ValidationLimits.MAX_NOTE_LENGTH) note = it }
            )

            EditSaveButtonIncome(
                onClick = { validateAndSave() },
                enabled = amount.isNotEmpty() && !isSaving,
                walletColor = walletColor
            )
        }

        if (showCategoryPicker) {
            EditCategoryPickerDialogIncome(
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
                        Text("Updating income...")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditIncomeTopBar(onBack: () -> Unit) {
    TopAppBar(
        title = { Text("Edit Income", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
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
fun EditAmountInputSectionIncome(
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
        colors = CardDefaults.cardColors(containerColor = walletColor.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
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
                    placeholder = { Text("0.00", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.5f)) },
                    textStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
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
fun EditCategorySectionIncome(selectedCategory: String, onCategoryClick: () -> Unit) {
    val category = incomeCategories.find { it.name == selectedCategory } ?: incomeCategories[0]
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { onCategoryClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp).background(category.color.copy(0.15f), CircleShape), contentAlignment = Alignment.Center) {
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
fun EditDetailsSectionIncome(
    date: String,
    source: String,
    note: String,
    onDateClick: () -> Unit,
    onSourceChange: (String) -> Unit,
    onNoteChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(0.3f))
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
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                label = { Text("Add note (optional)") },
                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                supportingText = { Text("${note.length}/${ValidationLimits.MAX_NOTE_LENGTH}") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
fun EditSaveButtonIncome(onClick: () -> Unit, enabled: Boolean, walletColor: Color) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (isPressed) 0.95f else 1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "button_scale")

    Button(
        onClick = { isPressed = true; onClick(); isPressed = false },
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = walletColor, disabledContainerColor = walletColor.copy(0.4f)),
        modifier = Modifier.fillMaxWidth().padding(20.dp).scale(scale),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text("Update Income", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = Color.White), modifier = Modifier.padding(vertical = 8.dp))
    }
}

@Composable
fun EditCategoryPickerDialogIncome(selectedCategory: String, onCategorySelected: (String) -> Unit, onDismiss: () -> Unit) {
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
                                    .background(cat.color.copy(0.12f), CircleShape)
                                    .then(if (cat.name == selectedCategory) Modifier.scale(1.1f) else Modifier)
                                    .clickable { onCategorySelected(cat.name) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(cat.name, style = MaterialTheme.typography.bodySmall)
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
                                    .background(cat.color.copy(0.12f), CircleShape)
                                    .then(if (cat.name == selectedCategory) Modifier.scale(1.1f) else Modifier)
                                    .clickable { onCategorySelected(cat.name) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(cat.name, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
