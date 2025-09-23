package com.kishan.trackeasy

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kishan.trackeasy.data.DataStoreManager
import com.kishan.trackeasy.models.Country
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun loadCountriesFromAssets(context: Context): List<Country> {
    return try {
        val json = context.assets.open("countries.json").bufferedReader().use { it.readText() }
        val type = object : TypeToken<List<Country>>() {}.type
        Gson().fromJson(json, type)
    } catch (e: Exception) {
        e.printStackTrace()
        emptyList()
    }
}

class EditOnboardingActivity : ComponentActivity() {
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.navigationBarColor = android.graphics.Color.BLACK
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        val insetsController = WindowInsetsControllerCompat(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false

        @Suppress("DEPRECATION")
        val userData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getSerializableExtra("EXTRA_USER_DATA", UserData::class.java)
        } else {
            intent.getSerializableExtra("EXTRA_USER_DATA") as? UserData
        }

        if (userData == null) {
            Toast.makeText(this, "Failed to load user data", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            TrackEasyTheme(themeMode = themeMode, dynamicColor = false) {
                val scope = rememberCoroutineScope()
                EditProfileScreen(
                    userData = userData,
                    auth = auth,
                    firestore = firestore,
                    themeViewModel = themeViewModel,
                    onComplete = { finish() },
                    coroutineScope = scope
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun EditProfileScreen(
    userData: UserData,
    auth: FirebaseAuth,
    firestore: FirebaseFirestore,
    themeViewModel: ThemeViewModel,
    onComplete: () -> Unit,
    coroutineScope: CoroutineScope
) {
    var step by remember { mutableIntStateOf(1) }
    var isSaved by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val countries = remember { loadCountriesFromAssets(context) }
    var selectedCountry by remember { mutableStateOf(countries.find { it.name == userData.country } ?: countries.firstOrNull()) }
    var phone by remember { mutableStateOf(userData.phone.split(" ").getOrNull(1) ?: "") }
    val incomeList = remember {
        val list = mutableStateListOf<IncomeEntry>()
        var id = 0
        userData.salary.forEach { (src, amt) ->
            list.add(IncomeEntry(id++, src, amt))
        }
        if (list.isEmpty()) list.add(IncomeEntry(id, "Job", ""))
        list
    }
    val sourceOptions = listOf("Job", "Freelancing", "Business", "Investment", "Other")
    var walletName by remember { mutableStateOf(userData.walletName) }
    var walletColor by remember {
        mutableStateOf(
            try {
                Color(userData.walletColor.toColorInt())
            } catch (_: Exception) {
                colorScheme.primary
            }
        )
    }
    var startingBalance by remember { mutableStateOf(userData.startingBalance) }
    var isDarkMode by remember { mutableStateOf(userData.theme == "dark") }
    var nickname by remember { mutableStateOf(userData.nickname) }
    val tagline = "Every Expense Under Control"
    val notificationsEnabled = true // Always enabled
    val totalSalary = incomeList.sumOf { it.amount.toIntOrNull() ?: 0 }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            item {
                AnimatedContent(
                    targetState = isSaved,
                    transitionSpec = {
                        fadeIn(tween(600)) togetherWith
                                fadeOut(tween(300))
                    },
                    label = "Edit Flow"
                ) { saved ->
                    if (saved) {
                        val infiniteTransition = rememberInfiniteTransition()
                        val pulseScale by infiniteTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = 1.18f,
                            animationSpec = infiniteRepeatable(
                                tween(1600, easing = FastOutSlowInEasing),
                                RepeatMode.Reverse
                            ),
                            label = "pulse"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 400.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(340.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .background(colorScheme.primary.copy(alpha = 0.15f))
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val checkScale = remember { Animatable(0f) }
                                LaunchedEffect(Unit) {
                                    checkScale.animateTo(
                                        1f,
                                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 200f)
                                    )
                                }
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Saved",
                                    tint = Color(0xFF4CAF50),
                                    modifier = Modifier.size(140.dp).scale(checkScale.value)
                                )
                                Spacer(Modifier.height(40.dp))
                                var textVisible by remember { mutableStateOf(false) }
                                LaunchedEffect(Unit) {
                                    delay(300)
                                    textVisible = true
                                }
                                AnimatedVisibility(
                                    visible = textVisible,
                                    enter = fadeIn() + slideInVertically()
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            "Profile Updated!",
                                            fontSize = 30.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.primary
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            "All changes saved",
                                            fontSize = 18.sp,
                                            color = colorScheme.onBackground.copy(0.85f)
                                        )
                                    }
                                }
                            }
                        }
                        LaunchedEffect(Unit) {
                            delay(2800)
                            onComplete()
                        }
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = colorScheme.surface),
                            elevation = CardDefaults.cardElevation(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Header
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                                listOf(
                                                    colorScheme.primary.copy(0.12f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.wallet_logo),
                                        contentDescription = "Logo",
                                        modifier = Modifier.size(84.dp)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "TrackEasy",
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.primary
                                    )
                                    Text(
                                        "Edit Profile",
                                        fontSize = 15.sp,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }

                                // Main Content
                                Column(modifier = Modifier.padding(24.dp)) {
                                    when (step) {
                                        1 -> {
                                            EditCountryPicker(
                                                countries = countries,
                                                selected = selectedCountry,
                                                onSelect = { selectedCountry = it; phone = "" }
                                            )
                                            Spacer(Modifier.height(16.dp))
                                            OutlinedTextField(
                                                value = phone,
                                                onValueChange = {
                                                    val limit = selectedCountry?.phoneLength ?: 15
                                                    if (it.all { ch -> ch.isDigit() } && it.length <= limit) phone = it
                                                },
                                                label = { Text("Phone Number") },
                                                leadingIcon = { Text(selectedCountry?.code ?: "+00", color = colorScheme.onSurfaceVariant) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            Spacer(Modifier.height(16.dp))
                                            OutlinedTextField(
                                                value = selectedCountry?.currency ?: "",
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("Currency") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    disabledBorderColor = colorScheme.outline,
                                                    disabledTextColor = colorScheme.onSurface
                                                )
                                            )
                                            Spacer(Modifier.height(24.dp))
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(0.5f)),
                                                shape = RoundedCornerShape(16.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(16.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            "Income Sources",
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 16.sp
                                                        )
                                                        Text(
                                                            "Total: ${selectedCountry?.currency ?: ""} $totalSalary",
                                                            fontWeight = FontWeight.Bold,
                                                            color = colorScheme.primary
                                                        )
                                                    }
                                                    Spacer(Modifier.height(12.dp))
                                                    incomeList.forEachIndexed { idx, entry ->
                                                        key(entry.id) {
                                                            EditIncomeRow(
                                                                entry = entry,
                                                                sourceOptions = sourceOptions,
                                                                currency = selectedCountry?.currency ?: "₹",
                                                                onSourceChange = { incomeList[idx] = entry.copy(source = it) },
                                                                onAmountChange = { incomeList[idx] = entry.copy(amount = it) },
                                                                onDelete = { incomeList.removeAt(idx) }
                                                            )
                                                            if (idx < incomeList.size - 1) Spacer(Modifier.height(12.dp))
                                                        }
                                                    }
                                                    if (incomeList.isEmpty()) {
                                                        Box(
                                                            Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text("No income sources", color = colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                    Spacer(Modifier.height(12.dp))
                                                    OutlinedButton(
                                                        onClick = {
                                                            val newId = (incomeList.maxOfOrNull { it.id } ?: -1) + 1
                                                            incomeList.add(IncomeEntry(newId, "Job", ""))
                                                        },
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                                        Spacer(Modifier.width(8.dp))
                                                        Text("Add Income Source")
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(32.dp))
                                            Button(
                                                onClick = {
                                                    if (selectedCountry == null || phone.isBlank() || totalSalary <= 0) {
                                                        Toast.makeText(context, "Fill all fields and add income", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        step = 2
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                                shape = RoundedCornerShape(16.dp)
                                            ) {
                                                Text("Continue")
                                            }
                                        }
                                        2 -> {
                                            OutlinedTextField(
                                                value = walletName,
                                                onValueChange = { if (it.length <= 20) walletName = it },
                                                label = { Text("Wallet Name") },
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            Spacer(Modifier.height(20.dp))
                                            Text("Choose Wallet Color", fontWeight = FontWeight.Medium)
                                            Spacer(Modifier.height(12.dp))
                                            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                                listOf(
                                                    colorScheme.primary,
                                                    Color(0xFF2196F3),
                                                    Color(0xFF5C35AB),
                                                    Color(0xFFFFC0CB), // light pink
                                                    Color(0xFFB3E5FC)
                                                ).forEach { col ->
                                                    Box(
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(CircleShape)
                                                            .background(col)
                                                            .border(
                                                                width = if (walletColor == col) 4.dp else 0.dp,
                                                                color = if (walletColor == col) Color.White else Color.Transparent,
                                                                shape = CircleShape
                                                            )
                                                            .clickable { walletColor = col }
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(20.dp))
                                            OutlinedTextField(
                                                value = startingBalance,
                                                onValueChange = { if (it.all(Char::isDigit)) startingBalance = it },
                                                label = { Text("Starting Balance") },
                                                leadingIcon = { Text(selectedCountry?.currency ?: "₹", color = colorScheme.onSurfaceVariant) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp),
                                                supportingText = { Text("Max: ${selectedCountry?.currency ?: ""} $totalSalary") }
                                            )
                                            Spacer(Modifier.height(32.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(
                                                    onClick = { step = 1 },
                                                    modifier = Modifier.weight(1f).height(56.dp)
                                                ) {
                                                    Text("Back")
                                                }
                                                Button(
                                                    onClick = {
                                                        val bal = startingBalance.toIntOrNull() ?: 0
                                                        if (walletName.isBlank() || startingBalance.isBlank()) {
                                                            Toast.makeText(context, "Fill all fields", Toast.LENGTH_SHORT).show()
                                                        } else if (bal > totalSalary) {
                                                            Toast.makeText(context, "Balance cannot exceed salary", Toast.LENGTH_SHORT).show()
                                                        } else step = 3
                                                    },
                                                    modifier = Modifier.weight(1f).height(56.dp)
                                                ) {
                                                    Text("Continue")
                                                }
                                            }
                                        }
                                        3 -> {
                                            Text("Personalize Your Experience", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                            Spacer(Modifier.height(24.dp))
                                            Card(colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(0.5f)), shape = RoundedCornerShape(16.dp)) {
                                                Column(Modifier.padding(16.dp)) {
                                                    Text("Theme Preference", fontSize = 14.sp, color = colorScheme.onSurfaceVariant)
                                                    Spacer(Modifier.height(12.dp))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                        FilterChip(
                                                            selected = !isDarkMode,
                                                            onClick = { isDarkMode = false; themeViewModel.setTheme(ThemeMode.LIGHT) },
                                                            label = { Text("Light") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        FilterChip(
                                                            selected = isDarkMode,
                                                            onClick = { isDarkMode = true; themeViewModel.setTheme(ThemeMode.DARK) },
                                                            label = { Text("Dark") },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(40.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(
                                                    onClick = { step = 2 },
                                                    modifier = Modifier.weight(1f).height(56.dp)
                                                ) {
                                                    Text("Back")
                                                }
                                                Button(
                                                    onClick = { step = 4 },
                                                    modifier = Modifier.weight(1f).height(56.dp)
                                                ) {
                                                    Text("Continue")
                                                }
                                            }
                                        }
                                        4 -> {
                                            Text("Final Touch", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                            Spacer(Modifier.height(24.dp))
                                            OutlinedTextField(
                                                value = nickname,
                                                onValueChange = { if (it.length <= 15) nickname = it },
                                                label = { Text("Your Nickname") },
                                                placeholder = { Text("How should we call you?") },
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            Spacer(Modifier.height(16.dp))
                                            OutlinedTextField(
                                                value = tagline,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("Our Promise") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(16.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    disabledBorderColor = colorScheme.outline,
                                                    disabledTextColor = colorScheme.onSurface
                                                )
                                            )
                                            Spacer(Modifier.height(32.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(
                                                    onClick = { step = 3 },
                                                    modifier = Modifier.weight(1f).height(56.dp)
                                                ) {
                                                    Text("Back")
                                                }
                                                Button(
                                                    onClick = {
                                                        if (nickname.isBlank()) {
                                                            Toast.makeText(context, "Enter a nickname", Toast.LENGTH_SHORT).show()
                                                            return@Button
                                                        }
                                                        val uid = auth.currentUser?.uid ?: run {
                                                            Toast.makeText(context, "User not authenticated", Toast.LENGTH_SHORT).show()
                                                            return@Button
                                                        }
                                                        val salaryMap = incomeList
                                                            .filter { it.source.isNotBlank() && it.amount.isNotBlank() }
                                                            .associate { it.source to it.amount }
                                                        val updated = hashMapOf<String, Any>(
                                                            "country" to (selectedCountry?.name ?: ""),
                                                            "phone" to "${selectedCountry?.code ?: ""} $phone",
                                                            "currency" to (selectedCountry?.currency ?: ""),
                                                            "walletName" to walletName,
                                                            "walletColor" to String.format("#%06X", 0xFFFFFF and walletColor.toArgb()),
                                                            "startingBalance" to startingBalance,
                                                            "theme" to if (isDarkMode) "dark" else "light",
                                                            "nickname" to nickname,
                                                            "tagline" to tagline,
                                                            "notificationsEnabled" to true
                                                        )
                                                        firestore.collection("users").document(uid).set(updated, SetOptions.merge())
                                                            .addOnSuccessListener {
                                                                firestore.collection("users").document(uid).update("salary", salaryMap)
                                                                    .addOnSuccessListener {
                                                                        coroutineScope.launch {
                                                                            DataStoreManager(context).saveNotificationsEnabled(true)
                                                                        }
                                                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ) {
                                                                                ActivityCompat.requestPermissions(
                                                                                    context as ComponentActivity,
                                                                                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                                                                    1001
                                                                                )
                                                                            }
                                                                        }
                                                                        isSaved = true
                                                                    }
                                                            }
                                                            .addOnFailureListener {
                                                                Toast.makeText(context, "Update failed: ${it.message}", Toast.LENGTH_SHORT).show()
                                                            }
                                                    },
                                                    modifier = Modifier.weight(1f).height(56.dp),
                                                    shape = RoundedCornerShape(16.dp)
                                                ) {
                                                    Text("Save Changes")
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(32.dp))
                                EditProgressIndicator(currentStep = step)
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class IncomeEntry(val id: Int, val source: String, val amount: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditCountryPicker(
    countries: List<Country>,
    selected: Country?,
    onSelect: (Country) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selected?.name ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Select Country") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            countries.forEach { country ->
                val label = if (!country.code.isNullOrBlank()) "${country.code} ${country.name}" else country.name
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onSelect(country)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditIncomeRow(
    entry: IncomeEntry,
    sourceOptions: List<String>,
    currency: String,
    onSourceChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedOption by remember(entry.source) { mutableStateOf(if (entry.source in sourceOptions) entry.source else "Other") }
    var customSource by remember { mutableStateOf(if (entry.source !in sourceOptions) entry.source else "") }

    LaunchedEffect(entry.source) {
        if (entry.source in sourceOptions) selectedOption = entry.source
        else {
            selectedOption = "Other"
            customSource = entry.source
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = if (selectedOption == "Other") customSource else selectedOption,
                        onValueChange = {
                            if (selectedOption == "Other") {
                                val limited = if (it.length <= 15) it else it.take(15)
                                customSource = limited
                                onSourceChange(limited)
                            }
                        },
                        readOnly = selectedOption != "Other",
                        label = { Text("Source") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        sourceOptions.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt) },
                                onClick = {
                                    selectedOption = opt
                                    if (opt != "Other") onSourceChange(opt)
                                    else customSource = ""
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = entry.amount,
                onValueChange = { if (it.all(Char::isDigit)) onAmountChange(it) },
                label = { Text("Amount") },
                leadingIcon = { Text(currency) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
private fun EditProgressIndicator(currentStep: Int) {
    val colorScheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
        (1..4).forEach { step ->
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (step <= currentStep) colorScheme.primary else colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (step < currentStep) {
                    Icon(
                        painterResource(id = R.drawable.ic_menu_tick),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        step.toString(),
                        color = if (step == currentStep) Color.White else colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (step != 4) {
                Box(
                    Modifier
                        .height(2.dp)
                        .width(48.dp)
                        .background(if (step < currentStep) colorScheme.primary else colorScheme.surfaceVariant)
                )
            }
        }
    }
}