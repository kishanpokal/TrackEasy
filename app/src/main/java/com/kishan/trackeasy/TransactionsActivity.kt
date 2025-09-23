package com.kishan.trackeasy

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.Serializable
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat

// -----------------------------
// Top-level date helpers (visible everywhere)
// -----------------------------

/** Try to parse a date string with several common patterns. Returns Date or null. */
fun parseDateStringToDate(dateStr: String?): Date? {
    if (dateStr.isNullOrBlank()) return null
    val patterns = listOf(
        "dd MMM yyyy",    // 17 Aug 2025
        "dd MMMM yyyy",   // 17 August 2025
        "dd/MM/yyyy",     // 17/08/2025
        "yyyy-MM-dd",     // 2025-08-17
        "MM/dd/yyyy",     // 08/17/2025 (US-style)
        "dd-MM-yyyy"      // 17-08-2025
    )
    for (p in patterns) {
        try {
            val sdf = SimpleDateFormat(p, Locale.getDefault())
            sdf.isLenient = false
            return sdf.parse(dateStr)
        } catch (e: ParseException) {
            // try next
        } catch (e: Exception) {
            // ignore parse error
        }
    }
    return null
}

/** Produce a month label "MMM yyyy" for a transaction (from saved date string or fallback to createdAt). */
fun txnToMonthLabel(txn: Transaction): String? {
    parseDateStringToDate(txn.date)?.let {
        return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(it)
    }
    if (txn.createdAt > 0L) {
        return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(txn.createdAt))
    }
    return null
}

/** Produce a year label "yyyy" for a transaction (from saved date string or fallback to createdAt). */
fun txnToYearLabel(txn: Transaction): String? {
    parseDateStringToDate(txn.date)?.let {
        val cal = Calendar.getInstance().apply { time = it }
        return cal.get(Calendar.YEAR).toString()
    }
    if (txn.createdAt > 0L) {
        val cal = Calendar.getInstance().apply { timeInMillis = txn.createdAt }
        return cal.get(Calendar.YEAR).toString()
    }
    return null
}

/** Produce display date "dd MMM yyyy" for grouping (prefer saved date string). */
fun txnToDisplayDate(txn: Transaction): String {
    parseDateStringToDate(txn.date)?.let {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(it)
    }
    if (txn.createdAt > 0L) {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(txn.createdAt))
    }
    return txn.date.ifEmpty { "N/A" }
}

// -----------------------------
// Activity & UI
// -----------------------------

class TransactionsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } catch (e: Exception) {
            Log.w("TransactionsActivity", "Could not hide system bars: ${e.message}")
        }

        val userPreferences = UserPreferences(this)
        setContent {
            var userTheme by remember { mutableStateOf("light") }
            var settingsLoaded by remember { mutableStateOf(false) }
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
                            userTheme = doc.getString("theme") ?: "light"
                            val colorHex = doc.getString("walletColor") ?: settings.preferredWalletColor
                            colorHex?.let {
                                try { walletColor = Color(it.toColorInt()) } catch (e: Exception) { }
                            }
                        } else {
                            currency = settings.preferredCurrency ?: "₹"
                        }
                    } else {
                        currency = settings.preferredCurrency ?: "₹"
                    }
                    settings.preferredWalletColor?.let { colorHex ->
                        try { walletColor = Color(colorHex.toColorInt()) } catch (e: Exception) { }
                    }
                } catch (e: Exception) {
                    Log.e("TransactionsActivity", "Settings load failed", e)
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
                                userTheme = doc.getString("theme") ?: "light"
                                currency = doc.getString("currency") ?: currency
                                doc.getString("walletColor")?.let {
                                    try { walletColor = Color(it.toColorInt()) } catch (e: Exception) { }
                                }
                            }
                        }
                }
            }

            TrackEasyTheme(
                themeMode = if (userTheme == "dark") ThemeMode.DARK else ThemeMode.LIGHT
            ) {
                if (!settingsLoaded) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = walletColor)
                    }
                } else {
                    TransactionsScreen(
                        currency = currency,
                        walletColor = walletColor,
                        onBack = { finish() }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        } catch (e: Exception) {
            Log.w("TransactionsActivity", "Could not restore system bars: ${e.message}")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun TransactionsScreen(currency: String, walletColor: Color, onBack: () -> Unit) {
    val firestore = FirebaseFirestore.getInstance()
    val uid = FirebaseAuth.getInstance().currentUser?.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var incomes by remember { mutableStateOf<List<Transaction>>(emptyList()) }
    var expenses by remember { mutableStateOf<List<Transaction>>(emptyList()) }
    var transactions by remember { mutableStateOf<List<Transaction>>(emptyList()) }

    var filter by remember { mutableStateOf("All") }
    var selectedTransaction by remember { mutableStateOf<Transaction?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var startingBalance by remember { mutableStateOf(0.0) }

    // Selected month/year label states
    var selectedMonthLabel by remember { mutableStateOf<String?>(null) } // "Apr 2025"
    var selectedYearLabel by remember { mutableStateOf<String?>(null) } // "2024"

    var incomeListener: ListenerRegistration? = null
    var expenseListener: ListenerRegistration? = null

    fun parseAmount(raw: Any?): Double {
        return when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    fun parseCreatedAt(raw: Any?): Long {
        return when (raw) {
            is Timestamp -> raw.toDate().time
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull() ?: 0L
            else -> 0L
        }
    }

    fun parseString(raw: Any?): String {
        return when (raw) {
            is String -> raw
            is Number -> raw.toString()
            else -> ""
        }
    }

    LaunchedEffect(uid) {
        if (uid != null) {
            firestore.collection("users").document(uid)
                .get()
                .addOnSuccessListener { doc ->
                    startingBalance = doc.getString("startingBalance")?.toDoubleOrNull() ?: 0.0
                }
        }
    }

    DisposableEffect(uid) {
        if (uid == null) {
            isLoading = false
            onDispose {}
        } else {
            try {
                incomeListener = firestore.collection("users")
                    .document(uid)
                    .collection("incomes")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.e("Transactions", "Income listener error: ${error.message}", error)
                            return@addSnapshotListener
                        }
                        val list = snapshot?.documents?.mapNotNull { doc ->
                            try {
                                val data = doc.data ?: return@mapNotNull null
                                Transaction(
                                    id = doc.id,
                                    amount = parseAmount(data["amount"]),
                                    category = parseString(data["category"]),
                                    createdAt = parseCreatedAt(data["createdAt"]),
                                    currency = parseString(data["currency"]).ifEmpty { currency },
                                    date = parseString(data["date"]),
                                    time = parseString(data["time"]),
                                    note = parseString(data["note"]),
                                    type = "income",
                                    source = parseString(data["source"]).ifEmpty { null },
                                    receiptUrl = parseString(data["receiptUrl"]).ifEmpty { null }
                                )
                            } catch (ex: Exception) {
                                Log.w("Transactions", "Failed parse income doc ${doc.id}: ${ex.message}", ex)
                                null
                            }
                        } ?: emptyList()
                        incomes = list
                        transactions = (incomes + expenses).filter { it.createdAt > 0L || it.date.isNotBlank() }.sortedByDescending {
                            parseDateStringToDate(it.date)?.time ?: it.createdAt
                        }
                        isLoading = false
                    }
            } catch (ex: Exception) {
                Log.e("Transactions", "Failed to attach income listener: ${ex.message}", ex)
            }

            try {
                expenseListener = firestore.collection("users")
                    .document(uid)
                    .collection("expenses")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.e("Transactions", "Expense listener error: ${error.message}", error)
                            return@addSnapshotListener
                        }
                        val list = snapshot?.documents?.mapNotNull { doc ->
                            try {
                                val data = doc.data ?: return@mapNotNull null
                                Transaction(
                                    id = doc.id,
                                    amount = parseAmount(data["amount"]),
                                    category = parseString(data["category"]),
                                    createdAt = parseCreatedAt(data["createdAt"]),
                                    currency = parseString(data["currency"]).ifEmpty { currency },
                                    date = parseString(data["date"]),
                                    time = parseString(data["time"]),
                                    note = parseString(data["note"]),
                                    type = "expense",
                                    source = null,
                                    receiptUrl = parseString(data["receiptUrl"]).ifEmpty { null }
                                )
                            } catch (ex: Exception) {
                                Log.w("Transactions", "Failed parse expense doc ${doc.id}: ${ex.message}", ex)
                                null
                            }
                        } ?: emptyList()
                        expenses = list
                        transactions = (incomes + expenses).filter { it.createdAt > 0L || it.date.isNotBlank() }.sortedByDescending {
                            parseDateStringToDate(it.date)?.time ?: it.createdAt
                        }
                        isLoading = false
                    }
            } catch (ex: Exception) {
                Log.e("Transactions", "Failed to attach expense listener: ${ex.message}", ex)
            }

            onDispose {
                try {
                    incomeListener?.remove()
                } catch (e: Exception) {
                    Log.w("Transactions", "Failed to remove income listener: ${e.message}")
                }
                try {
                    expenseListener?.remove()
                } catch (e: Exception) {
                    Log.w("Transactions", "Failed to remove expense listener: ${e.message}")
                }
            }
        }
    }

    // Filtering logic: supports "All", "Income", "Expense", "Month:<label>", "Year:<label>"
    val filteredList = remember(transactions, filter, selectedMonthLabel, selectedYearLabel) {
        when {
            filter == "Income" -> transactions.filter { it.type == "income" }
            filter == "Expense" -> transactions.filter { it.type == "expense" }
            filter.startsWith("Month:") -> {
                val label = filter.removePrefix("Month:")
                transactions.filter { txn ->
                    txnToMonthLabel(txn) == label
                }
            }
            filter.startsWith("Year:") -> {
                val label = filter.removePrefix("Year:")
                transactions.filter { txn ->
                    txnToYearLabel(txn) == label
                }
            }
            filter == "Month" -> {
                // default to current month if none selected
                val now = Calendar.getInstance()
                val curLabel = SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(now.time)
                transactions.filter { txn -> txnToMonthLabel(txn) == curLabel }
            }
            filter == "Year" -> {
                val now = Calendar.getInstance()
                val curYear = now.get(Calendar.YEAR).toString()
                transactions.filter { txn -> txnToYearLabel(txn) == curYear }
            }
            else -> transactions
        }
    }

    val filteredIncome = remember(filteredList) {
        filteredList.filter { it.type == "income" }.sumOf { it.amount }
    }
    val filteredExpense = remember(filteredList) {
        filteredList.filter { it.type == "expense" }.sumOf { it.amount }
    }
    val filteredBalance = remember(filteredIncome, filteredExpense) {
        if (filter == "All") startingBalance + filteredIncome - filteredExpense
        else filteredIncome - filteredExpense
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Receipt,
                            contentDescription = null,
                            tint = walletColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Transactions",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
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
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item { Spacer(modifier = Modifier.height(12.dp)) }

            // Overview card first
            item {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + expandVertically()
                ) {
                    FilteredOverviewCard(
                        filter = when {
                            filter.startsWith("Month:") -> filter.removePrefix("Month:")
                            filter.startsWith("Year:") -> filter.removePrefix("Year:")
                            else -> filter
                        },
                        income = filteredIncome,
                        expense = filteredExpense,
                        balance = filteredBalance,
                        currency = currency,
                        walletColor = walletColor
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }

            // Filter chips moved BELOW the overview card
            item {
                ProfessionalFilterChips(
                    selectedFilter = filter,
                    onFilterChange = { newFilter ->
                        filter = newFilter
                        if (newFilter.startsWith("Month:")) {
                            selectedMonthLabel = newFilter.removePrefix("Month:")
                            selectedYearLabel = null
                        } else if (newFilter.startsWith("Year:")) {
                            selectedYearLabel = newFilter.removePrefix("Year:")
                            selectedMonthLabel = null
                        } else {
                            selectedMonthLabel = null
                            selectedYearLabel = null
                        }
                    },
                    walletColor = walletColor,
                    transactions = transactions,
                    selectedMonthLabel = selectedMonthLabel,
                    selectedYearLabel = selectedYearLabel
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }

            // Transaction List (grouping uses transaction saved date)
            when {
                isLoading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(48.dp),
                                color = walletColor
                            )
                        }
                    }
                }
                filteredList.isEmpty() -> {
                    item {
                        EmptyState(filter = filter, walletColor = walletColor)
                    }
                }
                else -> {
                    val groupedTransactions = filteredList.groupBy { txnToDisplayDate(it) }

                    groupedTransactions.forEach { (date, txnList) ->
                        item { DateHeader(date = date) }

                        items(
                            items = txnList,
                            key = { it.id }
                        ) { txn ->
                            ModernTransactionCard(
                                transaction = txn,
                                onClick = { selectedTransaction = txn }
                            )
                        }
                    }
                }
            }
        }

        selectedTransaction?.let { txn ->
            ModernTransactionDialog(
                transaction = txn,
                onDismiss = { selectedTransaction = null },
                onEdit = {
                    val intent = Intent(
                        context,
                        if (txn.type == "income") EditIncomeActivity::class.java
                        else EditExpenseActivity::class.java
                    )
                    intent.putExtra("transaction", txn)
                    context.startActivity(intent)
                    selectedTransaction = null
                },
                onDelete = {
                    scope.launch {
                        try {
                            firestore.collection("users")
                                .document(uid!!)
                                .collection(if (txn.type == "income") "incomes" else "expenses")
                                .document(txn.id)
                                .delete()
                                .await()
                            Toast.makeText(
                                context,
                                "${txn.type.replaceFirstChar { it.uppercase() }} deleted",
                                Toast.LENGTH_SHORT
                            ).show()
                            selectedTransaction = null
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                "Failed to delete: ${e.message}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfessionalFilterChips(
    selectedFilter: String,
    onFilterChange: (String) -> Unit,
    walletColor: Color,
    transactions: List<Transaction>,
    selectedMonthLabel: String? = null,
    selectedYearLabel: String? = null
) {
    val filters = listOf(
        FilterOption("All", Icons.Default.List),
        FilterOption("Income", Icons.Default.TrendingUp),
        FilterOption("Expense", Icons.Default.TrendingDown),
        FilterOption("Month", Icons.Default.CalendarMonth),
        FilterOption("Year", Icons.Default.CalendarToday)
    )

    // Build available months (distinct) from transactions (use saved date string or fallback)
    val monthFormatter = SimpleDateFormat("MMM yyyy", Locale.getDefault())
    val availableMonthLabels = remember(transactions) {
        transactions.mapNotNull { txn ->
            try {
                txn.date.takeIf { it.isNotBlank() }?.let { dStr ->
                    val parsed = parseDateStringToDate(dStr)
                    parsed?.let { monthFormatter.format(it) }
                } ?: run {
                    if (txn.createdAt > 0L) monthFormatter.format(Date(txn.createdAt)) else null
                }
            } catch (e: Exception) {
                null
            }
        }.distinct().sortedWith(compareByDescending { label ->
            runCatching { monthFormatter.parse(label)?.time ?: 0L }.getOrDefault(0L)
        })
    }

    val availableYears = remember(transactions) {
        transactions.mapNotNull { txn ->
            try {
                txn.date.takeIf { it.isNotBlank() }?.let { dStr ->
                    val parsed = parseDateStringToDate(dStr)
                    parsed?.let {
                        val c = Calendar.getInstance().apply { time = it }
                        c.get(Calendar.YEAR)
                    }
                } ?: run {
                    if (txn.createdAt > 0L) {
                        val c = Calendar.getInstance().apply { timeInMillis = txn.createdAt }
                        c.get(Calendar.YEAR)
                    } else null
                }
            } catch (e: Exception) {
                null
            }
        }.distinct().sortedDescending()
    }

    var showMonthMenu by remember { mutableStateOf(false) }
    var showYearMenu by remember { mutableStateOf(false) }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(filters) { filterOption ->
            val isSelected = when {
                filterOption.name == "Month" && selectedFilter.startsWith("Month:") -> true
                filterOption.name == "Year" && selectedFilter.startsWith("Year:") -> true
                else -> selectedFilter == filterOption.name
            }

            val displayLabel = when (filterOption.name) {
                "Month" -> selectedMonthLabel ?: "Month"
                "Year" -> selectedYearLabel ?: "Year"
                else -> filterOption.name
            }

            Box {
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        when (filterOption.name) {
                            "Month" -> {
                                showMonthMenu = true
                                onFilterChange("Month")
                            }
                            "Year" -> {
                                showYearMenu = true
                                onFilterChange("Year")
                            }
                            else -> {
                                onFilterChange(filterOption.name)
                                showMonthMenu = false
                                showYearMenu = false
                            }
                        }
                    },
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = displayLabel,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = filterOption.icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = walletColor,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = if (isSelected) walletColor else Color.Transparent,
                        selectedBorderColor = walletColor,
                        borderWidth = 0.dp,
                        selectedBorderWidth = 0.dp
                    )
                )

                // Month dropdown
                if (filterOption.name == "Month") {
                    DropdownMenu(
                        expanded = showMonthMenu,
                        onDismissRequest = { showMonthMenu = false }
                    ) {
                        if (availableMonthLabels.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No months available") },
                                onClick = { showMonthMenu = false }
                            )
                        } else {
                            availableMonthLabels.forEach { monthLabel ->
                                DropdownMenuItem(
                                    text = { Text(monthLabel) },
                                    onClick = {
                                        onFilterChange("Month:$monthLabel")
                                        showMonthMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("All Months") },
                                onClick = {
                                    onFilterChange("All")
                                    showMonthMenu = false
                                }
                            )
                        }
                    }
                }

                // Year dropdown
                if (filterOption.name == "Year") {
                    DropdownMenu(
                        expanded = showYearMenu,
                        onDismissRequest = { showYearMenu = false }
                    ) {
                        if (availableYears.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No years available") },
                                onClick = { showYearMenu = false }
                            )
                        } else {
                            availableYears.forEach { year ->
                                DropdownMenuItem(
                                    text = { Text(year.toString()) },
                                    onClick = {
                                        onFilterChange("Year:${year}")
                                        showYearMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("All Years") },
                                onClick = {
                                    onFilterChange("All")
                                    showYearMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FilteredOverviewCard(
    filter: String,
    income: Double,
    expense: Double,
    balance: Double,
    currency: String,
    walletColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(4.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        walletColor.copy(alpha = 0.12f),
                        walletColor.copy(alpha = 0.04f)
                    )
                )
            )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (filter) {
                            "Month" -> "This Month"
                            "Year" -> "This Year"
                            else -> filter
                        },
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleLarge,
                        color = walletColor
                    )

                    if (filter != "All") {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = walletColor.copy(alpha = 0.15f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = null,
                                    tint = walletColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Filtered",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = walletColor
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OverviewRow(
                        label = "Income",
                        amount = income,
                        currency = currency,
                        color = Color(0xFF4CAF50),
                        icon = Icons.Default.ArrowUpward
                    )

                    OverviewRow(
                        label = "Expense",
                        amount = expense,
                        currency = currency,
                        color = Color(0xFFE53935),
                        icon = Icons.Default.ArrowDownward
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                    )

                    OverviewRow(
                        label = if (filter == "All") "Net Balance" else "Net",
                        amount = balance,
                        currency = currency,
                        color = if (balance >= 0) Color(0xFF4CAF50) else Color(0xFFE53935),
                        icon = Icons.Default.AccountBalanceWallet,
                        isTotal = true
                    )
                }
            }
        }
    }
}

@Composable
fun OverviewRow(
    label: String,
    amount: Double,
    currency: String,
    color: Color,
    icon: ImageVector,
    isTotal: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = if (isTotal) MaterialTheme.typography.titleMedium
                else MaterialTheme.typography.bodyLarge,
                fontWeight = if (isTotal) FontWeight.Bold else FontWeight.Medium,
                color = if (isTotal) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = formatCurrency(amount, currency),
            style = if (isTotal) MaterialTheme.typography.titleLarge
            else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
fun DateHeader(date: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        )
        Text(
            text = date,
            modifier = Modifier.padding(horizontal = 12.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        )
    }
}

@Composable
fun ModernTransactionCard(
    transaction: Transaction,
    onClick: () -> Unit
) {
    val isIncome = transaction.type == "income"
    val amountColor = if (isIncome) Color(0xFF4CAF50) else Color(0xFFFF5252)
    val icon = getCategoryIcon(transaction.category)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(amountColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = amountColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = transaction.category,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // SHOW saved date (transaction.date) instead of time
                    Text(
                        text = transaction.date.ifEmpty { txnToDisplayDate(transaction) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (transaction.note.isNotEmpty()) {
                    Text(
                        text = transaction.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = (if (isIncome) "+" else "-") + formatCurrency(transaction.amount, transaction.currency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
                transaction.source?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyState(filter: String, walletColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(walletColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (filter) {
                        "Income" -> Icons.Default.TrendingUp
                        "Expense" -> Icons.Default.TrendingDown
                        "Month" -> Icons.Default.CalendarMonth
                        "Year" -> Icons.Default.CalendarToday
                        else -> Icons.Outlined.Receipt
                    },
                    contentDescription = null,
                    modifier = Modifier.size(60.dp),
                    tint = walletColor.copy(alpha = 0.5f)
                )
            }
            Text(
                text = when (filter) {
                    "Income" -> "No Income Transactions"
                    "Expense" -> "No Expense Transactions"
                    "Month" -> "No Transactions This Month"
                    "Year" -> "No Transactions This Year"
                    else -> "No Transactions Yet"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = when (filter) {
                    "Income" -> "Add your first income to start tracking"
                    "Expense" -> "Add your first expense to start tracking"
                    "Month" -> "Start adding transactions for this month"
                    "Year" -> "Start adding transactions for this year"
                    else -> "Your transactions will appear here"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernTransactionDialog(
    transaction: Transaction,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isIncome = transaction.type == "income"
    val amountColor = if (isIncome) Color(0xFF4CAF50) else Color(0xFFFF5252)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.clip(RoundedCornerShape(28.dp))
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(amountColor.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = getCategoryIcon(transaction.category),
                                contentDescription = null,
                                tint = amountColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = transaction.category,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = amountColor.copy(alpha = 0.1f)
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = (if (isIncome) "+" else "-") + formatCurrency(transaction.amount, transaction.currency),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = amountColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DetailRow(
                        icon = Icons.Default.CalendarToday,
                        label = "Date",
                        value = transaction.date.ifEmpty { txnToDisplayDate(transaction) }
                    )

                    if (transaction.time.isNotEmpty()) {
                        DetailRow(
                            icon = Icons.Default.Schedule,
                            label = "Time",
                            value = transaction.time
                        )
                    }

                    transaction.source?.let {
                        DetailRow(
                            icon = Icons.Default.AccountBalanceWallet,
                            label = "Source",
                            value = it
                        )
                    }

                    if (transaction.note.isNotEmpty()) {
                        DetailRow(
                            icon = Icons.Default.Notes,
                            label = "Note",
                            value = transaction.note
                        )
                    }

                    transaction.receiptUrl?.let {
                        DetailRow(
                            icon = Icons.Default.Image,
                            label = "Receipt",
                            value = "Attached"
                        )
                    }

                    DetailRow(
                        icon = if (isIncome) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        label = "Type",
                        value = transaction.type.replaceFirstChar { it.uppercase() }
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onEdit,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                    Button(
                        onClick = onDelete,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }
}

@Composable
fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

fun getCategoryIcon(category: String): ImageVector {
    return when (category.lowercase(Locale.getDefault())) {
        "food", "food & dining" -> Icons.Default.Restaurant
        "transport", "transportation" -> Icons.Default.DirectionsCar
        "shopping" -> Icons.Default.ShoppingCart
        "entertainment" -> Icons.Default.Movie
        "bills", "utilities" -> Icons.Default.Receipt
        "healthcare", "health" -> Icons.Default.LocalHospital
        "education" -> Icons.Default.School
        "travel" -> Icons.Default.Flight
        "salary", "income" -> Icons.Default.AccountBalance
        "freelance", "business" -> Icons.Default.BusinessCenter
        "investment" -> Icons.Default.TrendingUp
        "rent", "housing" -> Icons.Default.Home
        "gift", "gifts" -> Icons.Default.CardGiftcard
        else -> Icons.Default.Category
    }
}

data class Transaction(
    val id: String,
    val amount: Double,
    val category: String,
    val createdAt: Long,
    val currency: String,
    val date: String,
    val time: String,
    val note: String,
    val type: String,
    val source: String? = null,
    val receiptUrl: String? = null
) : Serializable

data class FilterOption(
    val name: String,
    val icon: ImageVector
)

private fun formatCurrency(amount: Double, currency: String): String {
    return if (amount % 1.0 < 0.001) {
        String.format(Locale.getDefault(), "$currency%,.0f", amount)
    } else {
        String.format(Locale.getDefault(), "$currency%,.2f", amount)
    }
}
