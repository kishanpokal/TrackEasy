package com.kishan.trackeasy.expense

import com.kishan.trackeasy.data.UserPreferences
import com.kishan.trackeasy.income.EditIncomeActivity

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.geometry.Offset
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
import androidx.core.view.WindowCompat
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import androidx.compose.ui.input.nestedscroll.nestedScroll
import java.io.Serializable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/* ---------------- DATE & NUMBER UTILITY FUNCTIONS ---------------- */
fun parseDateStringToDate(dateStr: String?): Date? {
    if (dateStr.isNullOrBlank()) return null
    val patterns = listOf("dd MMM yyyy", "dd MMMM yyyy", "dd/MM/yyyy", "yyyy-MM-dd", "MM/dd/yyyy", "dd-MM-yyyy")
    for (p in patterns) {
        try {
            val sdf = SimpleDateFormat(p, Locale.getDefault())
            sdf.isLenient = false
            return sdf.parse(dateStr)
        } catch (e: Exception) { }
    }
    return null
}

fun getTxnTimestamp(txn: Transaction): Long {
    return parseDateStringToDate(txn.date)?.time ?: txn.createdAt
}

fun txnToDisplayDate(txn: Transaction): String {
    val time = getTxnTimestamp(txn)
    if (time == 0L) return "N/A"

    val cal = Calendar.getInstance().apply { timeInMillis = time }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }

    return when {
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) && cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today"
        cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) && cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday"
        else -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(time))
    }
}

private fun formatTransactionAmount(amount: Double, currency: String): String {
    return if (amount % 1.0 < 0.001) {
        "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmountNoDecimals(amount)}"
    } else {
        "$currency${com.kishan.trackeasy.utils.CurrencyUtils.formatAmount(amount)}"
    }
}

private fun formatCompactAmount(amount: Double, currency: String): String {
    val absVal = abs(amount)
    val prefix = if (amount < 0) "-" else ""
    return when {
        absVal >= 1_00_00_000 -> String.format(Locale.getDefault(), "$prefix$currency%.2fCr", absVal / 1_00_00_000)
        absVal >= 1_00_000 -> String.format(Locale.getDefault(), "$prefix$currency%.2fL", absVal / 1_00_000)
        else -> formatTransactionAmount(amount, currency)
    }
}

/* ---------------- DATA CLASSES ---------------- */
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

enum class SortOption { NEWEST, OLDEST, AMOUNT_HIGH, AMOUNT_LOW }

data class AdvancedFilterState(
    val type: String? = null, // null for "All", "income", "expense"
    val categories: Set<String> = emptySet(),
    val sortBy: SortOption = SortOption.NEWEST,
    val dateRange: Pair<Long, Long>? = null
)

/* ---------------- ACTIVITY ---------------- */
class TransactionsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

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
                        val doc = FirebaseFirestore.getInstance().collection("users").document(uid).get().await()
                        if (doc.exists()) {
                            currency = doc.getString("currency") ?: settings.preferredCurrency ?: "₹"
                            userTheme = doc.getString("theme") ?: "light"
                            doc.getString("walletColor")?.let {
                                try { walletColor = Color(it.toColorInt()) } catch (e: Exception) { }
                            }
                        }
                    }
                } finally { settingsLoaded = true }
            }

            TrackEasyTheme(themeMode = when (userTheme ) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }) {
                if (!settingsLoaded) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(top = 80.dp)
                    ) {
                        repeat(6) {
                            com.kishan.trackeasy.ui.components.TransactionItemSkeleton()
                        }
                    }
                } else {
                    TransactionsMainScreen(currency = currency, walletColor = walletColor, onBack = { finish() })
                }
            }
        }
    }
}

/* ---------------- MAIN SCREEN ---------------- */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionsMainScreen(currency: String, walletColor: Color, onBack: () -> Unit) {
    val firestore = FirebaseFirestore.getInstance()
    val uid = FirebaseAuth.getInstance().currentUser?.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var transactions by remember { mutableStateOf<List<Transaction>>(emptyList()) }
    var filterState by remember { mutableStateOf(AdvancedFilterState()) }
    
    var selectedTransaction by remember { mutableStateOf<Transaction?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var transactionToDelete by remember { mutableStateOf<Transaction?>(null) }
    
    var isLoading by remember { mutableStateOf(true) }
    var startingBalance by remember { mutableStateOf(0.0) }

    LaunchedEffect(uid) {
        if (uid != null) {
            firestore.collection("users").document(uid).get().addOnSuccessListener { doc ->
                startingBalance = doc.getString("startingBalance")?.toDoubleOrNull() ?: 0.0
            }
        }
    }

    DisposableEffect(uid) {
        if (uid == null) { isLoading = false; return@DisposableEffect onDispose {} }
        var incomesList = emptyList<Transaction>()
        var expensesList = emptyList<Transaction>()

        fun updateCombined() {
            transactions = (incomesList + expensesList)
                .filter { it.createdAt > 0L || it.date.isNotBlank() }
            isLoading = false
        }

        fun parse(doc: com.google.firebase.firestore.DocumentSnapshot, type: String): Transaction? {
            return try {
                val data = doc.data ?: return null
                Transaction(
                    id = doc.id,
                    amount = (data["amount"] as? Number)?.toDouble() ?: (data["amount"] as? String)?.toDoubleOrNull() ?: 0.0,
                    category = data["category"]?.toString() ?: "",
                    createdAt = (data["createdAt"] as? Timestamp)?.toDate()?.time ?: (data["createdAt"] as? Number)?.toLong() ?: 0L,
                    currency = data["currency"]?.toString()?.ifEmpty { currency } ?: currency,
                    date = data["date"]?.toString() ?: "",
                    time = data["time"]?.toString() ?: "",
                    note = data["note"]?.toString() ?: "",
                    type = type,
                    source = data["source"]?.toString()?.ifEmpty { null },
                    receiptUrl = data["receiptUrl"]?.toString()?.ifEmpty { null }
                )
            } catch (ex: Exception) { null }
        }

        val incL = firestore.collection("users").document(uid).collection("incomes").addSnapshotListener { snap, _ ->
            incomesList = snap?.documents?.mapNotNull { parse(it, "income") } ?: emptyList()
            updateCombined()
        }
        val expL = firestore.collection("users").document(uid).collection("expenses").addSnapshotListener { snap, _ ->
            expensesList = snap?.documents?.mapNotNull { parse(it, "expense") } ?: emptyList()
            updateCombined()
        }
        onDispose { incL.remove(); expL.remove() }
    }

    val filteredList = remember(transactions, filterState) {
        var result = transactions

        if (filterState.type != null) {
            result = result.filter { it.type == filterState.type }
        }
        if (filterState.categories.isNotEmpty()) {
            result = result.filter { filterState.categories.contains(it.category) }
        }
        if (filterState.dateRange != null) {
            val (start, end) = filterState.dateRange!!
            result = result.filter { getTxnTimestamp(it) in (start..end) }
        }

        when (filterState.sortBy) {
            SortOption.NEWEST -> result.sortedByDescending { getTxnTimestamp(it) }
            SortOption.OLDEST -> result.sortedBy { getTxnTimestamp(it) }
            SortOption.AMOUNT_HIGH -> result.sortedByDescending { it.amount }
            SortOption.AMOUNT_LOW -> result.sortedBy { it.amount }
        }
    }

    val filteredIncome = remember(filteredList) { filteredList.filter { it.type == "income" }.sumOf { it.amount } }
    val filteredExpense = remember(filteredList) { filteredList.filter { it.type == "expense" }.sumOf { it.amount } }
    val filteredBalance = remember(filteredIncome, filteredExpense, filterState, startingBalance) {
        val isAllFiltered = filterState.type == null && filterState.categories.isEmpty() && filterState.dateRange == null
        if (isAllFiltered) startingBalance + filteredIncome - filteredExpense else filteredIncome - filteredExpense
    }

    var isRefreshing by remember { mutableStateOf(false) }
    val pullRefreshState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    
    if (pullRefreshState.isRefreshing) {
        LaunchedEffect(true) {
            isRefreshing = true
            kotlinx.coroutines.delay(1000) // Fake delay since firestore is realtime
            isRefreshing = false
            pullRefreshState.endRefresh()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Transactions", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Box(modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .nestedScroll(pullRefreshState.nestedScrollConnection)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
            item {
                TransactionSummaryCard(
                    filterState = filterState,
                    income = filteredIncome,
                    expense = filteredExpense,
                    balance = filteredBalance,
                    currency = currency,
                    walletColor = walletColor
                )
            }
            item {
                AdvancedTransactionFilterBar(
                    currentFilterState = filterState,
                    onOpenFilterMenu = { showFilterSheet = true },
                    onClearFilters = { filterState = AdvancedFilterState() },
                    walletColor = walletColor
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            when {
                isLoading -> {
					items(5) {
						com.kishan.trackeasy.ui.components.TransactionItemSkeleton()
					}
				}
                filteredList.isEmpty() -> item { TransactionEmptyState(walletColor = walletColor) }
                else -> {
                    val grouped = filteredList.groupBy { txnToDisplayDate(it) }
                    grouped.forEach { (dateStr, txns) ->
                        stickyHeader { TransactionDateStickyHeader(dateStr) }
                        items(txns, key = { it.id }) { txn ->
                            EnhancedTransactionCard(
                                transaction = txn,
                                onClick = { selectedTransaction = txn },
                                modifier = Modifier.animateItemPlacement()
                            )
                        }
                    }
                }
            }
        } // End LazyColumn
        
        androidx.compose.material3.pulltorefresh.PullToRefreshContainer(
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = walletColor
        )
    } // End Box

    if (selectedTransaction != null) {
            TransactionDetailsBottomSheet(
                transaction = selectedTransaction!!,
                onDismiss = { selectedTransaction = null },
                onEdit = {
                    val txn = selectedTransaction!!
                    val intent = Intent(context, if (txn.type == "income") EditIncomeActivity::class.java else EditExpenseActivity::class.java)
                    intent.putExtra("transaction", txn)
                    context.startActivity(intent)
                    selectedTransaction = null
                },
                onDelete = {
                    transactionToDelete = selectedTransaction
                }
            )
        }

        if (transactionToDelete != null) {
            AlertDialog(
                onDismissRequest = { transactionToDelete = null },
                title = { Text("Delete Transaction", fontWeight = FontWeight.Bold) },
                text = { Text("Are you sure you want to delete this ${transactionToDelete!!.type}? This action cannot be undone.") },
                confirmButton = {
                    Button(
                        onClick = {
                            val txn = transactionToDelete!!
                            scope.launch {
                                try {
                                    firestore.collection("users").document(uid!!)
                                        .collection(if (txn.type == "income") "incomes" else "expenses")
                                        .document(txn.id).delete().await()
                                    Toast.makeText(context, "Deleted successfully", Toast.LENGTH_SHORT).show()
                                    selectedTransaction = null
                                } catch (e: Exception) { Toast.makeText(context, "Delete failed", Toast.LENGTH_SHORT).show() }
                                transactionToDelete = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.onError)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { transactionToDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showFilterSheet) {
            AdvancedFilterBottomSheet(
                initialState = filterState,
                transactions = transactions,
                onDismiss = { showFilterSheet = false },
                onApply = { newState ->
                    filterState = newState
                    showFilterSheet = false
                },
                walletColor = walletColor
            )
        }
    }
}
/* ---------------- ADVANCED SUMMARY CARD ---------------- */
@Composable
fun TransactionSummaryCard(
    filterState: AdvancedFilterState,
    income: Double,
    expense: Double,
    balance: Double,
    currency: String,
    walletColor: Color
) {
    val balanceColor = if (balance >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252)
    val savingsRate = if (income > 0) ((income - expense) / income * 100).coerceIn(0.0, 100.0) else 0.0

    val displayTitle = when {
        filterState.type == "income" -> "Income Total"
        filterState.type == "expense" -> "Expense Total"
        filterState.dateRange != null -> {
            val sdf = SimpleDateFormat("dd MMM", Locale.getDefault())
            "${sdf.format(Date(filterState.dateRange.first))} - ${sdf.format(Date(filterState.dateRange.second))}"
        }
        filterState.categories.isNotEmpty() -> "Selected Categories"
        else -> "Net Balance"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .shadow(24.dp, RoundedCornerShape(32.dp), spotColor = walletColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().background(
                brush = Brush.verticalGradient(
                    colors = listOf(walletColor.copy(alpha = 0.2f), MaterialTheme.colorScheme.surface)
                )
            )
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(color = walletColor.copy(alpha = 0.1f), radius = size.width * 0.5f, center = Offset(size.width, 0f))
                drawCircle(color = walletColor.copy(alpha = 0.05f), radius = size.width * 0.3f, center = Offset(0f, size.height))
            }

            Column(modifier = Modifier.padding(28.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayTitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatCompactAmount(balance, currency),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Black,
                            color = balanceColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (filterState.type == null && filterState.categories.isEmpty() && filterState.dateRange == null && income > 0) {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.background.copy(alpha = 0.6f)) {
                            Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Saved", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                Text("${savingsRate.toInt()}%", fontSize = 18.sp, color = walletColor, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SummaryMiniCard(modifier = Modifier.weight(1f), title = "Income", amount = income, currency = currency, icon = Icons.Default.ArrowUpward, color = Color(0xFF4CAF50))
                    SummaryMiniCard(modifier = Modifier.weight(1f), title = "Expense", amount = expense, currency = currency, icon = Icons.Default.ArrowDownward, color = Color(0xFFFF5252))
                }
            }
        }
    }
}

@Composable
fun SummaryMiniCard(modifier: Modifier, title: String, amount: Double, currency: String, icon: ImageVector, color: Color) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(color.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
            }
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = formatCompactAmount(amount, currency),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/* ---------------- ADVANCED FILTER ROW & BOTTOM SHEET ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedTransactionFilterBar(
    currentFilterState: AdvancedFilterState,
    onOpenFilterMenu: () -> Unit,
    onClearFilters: () -> Unit,
    walletColor: Color
) {
    val isFiltered = currentFilterState != AdvancedFilterState()

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterPill(
                label = "Filters & Sort",
                icon = Icons.Default.Tune,
                isSelected = isFiltered,
                color = walletColor,
                onClick = onOpenFilterMenu
            )
        }
        if (isFiltered) {
            item {
                Surface(
                    onClick = onClearFilters,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.height(36.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Clear, "Clear Filters", modifier = Modifier.size(16.dp))
                        Text("Clear", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        if (currentFilterState.type != null) {
            val typeLabel = currentFilterState.type.replaceFirstChar { it.uppercase() }
            item { FilterPill(label = typeLabel, isSelected = true, color = walletColor, onClick = onOpenFilterMenu) }
        }
        if (currentFilterState.categories.isNotEmpty()) {
            val count = currentFilterState.categories.size
            item { FilterPill(label = "$count Categories", isSelected = true, color = walletColor, onClick = onOpenFilterMenu) }
        }
        
        if (currentFilterState.sortBy != SortOption.NEWEST) {
            val sortLabel = when (currentFilterState.sortBy) {
                SortOption.OLDEST -> "Oldest"
                SortOption.AMOUNT_HIGH -> "Highest Amount"
                SortOption.AMOUNT_LOW -> "Lowest Amount"
                else -> ""
            }
            item { FilterPill(label = sortLabel, isSelected = true, color = walletColor, onClick = onOpenFilterMenu) }
        }
    }
}

@Composable
fun FilterPill(label: String, icon: ImageVector? = null, isSelected: Boolean, color: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (isSelected) color else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) Icon(icon, null, modifier = Modifier.size(16.dp))
            Text(label, fontSize = 14.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedFilterBottomSheet(
    initialState: AdvancedFilterState,
    transactions: List<Transaction>,
    onDismiss: () -> Unit,
    onApply: (AdvancedFilterState) -> Unit,
    walletColor: Color
) {
    var state by remember { mutableStateOf(initialState) }
    val availableCategories = remember(transactions) { transactions.map { it.category }.distinct().sorted() }
    
    // Custom Date Selection State
    var showCustomDateDialog by remember { mutableStateOf(false) }
    val dateRangePickerState = rememberDateRangePickerState()

    if (showCustomDateDialog) {
        DatePickerDialog(
            onDismissRequest = { showCustomDateDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = dateRangePickerState.selectedStartDateMillis
                        val end = dateRangePickerState.selectedEndDateMillis
                        if (start != null && end != null) {
                            state = state.copy(dateRange = Pair(start, end + 86399999L))
                        }
                        showCustomDateDialog = false
                    }
                ) { Text("Apply", color = walletColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDateDialog = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(state = dateRangePickerState, title = { Text("Select Range", modifier = Modifier.padding(16.dp)) }, modifier = Modifier.weight(1f))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("Filter & Sort", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(24.dp))
            
            // TYPE
            Text("Transaction Type", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "All", "income" to "Income", "expense" to "Expense").forEach { (type, label) ->
                    FilterPill(label = label, isSelected = state.type == type, color = walletColor) {
                        state = state.copy(type = type)
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // SORT BY
            Text("Sort By", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SortOption.values().toList()) { option ->
                    val label = when(option) { SortOption.NEWEST -> "Newest"; SortOption.OLDEST -> "Oldest"; SortOption.AMOUNT_HIGH -> "Highest Amount"; SortOption.AMOUNT_LOW -> "Lowest Amount" }
                    FilterPill(label = label, isSelected = state.sortBy == option, color = walletColor) {
                        state = state.copy(sortBy = option)
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // DATE
            Text("Date Range", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill(label = "All Time", isSelected = state.dateRange == null, color = walletColor) { state = state.copy(dateRange = null) }
                FilterPill(
                    label = if (state.dateRange != null) {
                        val sdf = SimpleDateFormat("dd MMM", Locale.getDefault())
                        "${sdf.format(Date(state.dateRange!!.first))} - ${sdf.format(Date(state.dateRange!!.second))}"
                    } else "Custom Range",
                    icon = Icons.Default.DateRange,
                    isSelected = state.dateRange != null,
                    color = walletColor
                ) { showCustomDateDialog = true }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // CATEGORIES
            if (availableCategories.isNotEmpty()) {
                Text("Categories", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableCategories) { cat ->
                        val isSelected = state.categories.contains(cat)
                        FilterPill(label = cat, isSelected = isSelected, color = walletColor) {
                            val newSet = if (isSelected) state.categories - cat else state.categories + cat
                            state = state.copy(categories = newSet)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }

            // ACTION BUTTONS
            Button(
                onClick = { onApply(state) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = walletColor)
            ) {
                Text("Apply Filters", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

/* ---------------- STICKY DATE HEADER ---------------- */
@Composable
fun TransactionDateStickyHeader(dateStr: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.95f))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = dateStr,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/* ---------------- ENHANCED TRANSACTION CARD ---------------- */
@Composable
fun EnhancedTransactionCard(transaction: Transaction, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isIncome = transaction.type == "income"
    val amountColor = if (isIncome) Color(0xFF4CAF50) else Color(0xFFFF5252)
    val icon = getTransactionIcon(transaction.category)

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(amountColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = amountColor, modifier = Modifier.size(24.dp))
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = transaction.category,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (transaction.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = transaction.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (isIncome) "+" else "-") + formatTransactionAmount(transaction.amount, transaction.currency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = amountColor,
                    maxLines = 1
                )
                if (transaction.time.isNotBlank()) {
                    Text(
                        text = transaction.time,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/* ---------------- EMPTY STATE ---------------- */
@Composable
fun TransactionEmptyState(walletColor: Color) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(120.dp).background(walletColor.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.ReceiptLong, null, tint = walletColor, modifier = Modifier.size(60.dp))
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text("No Transactions Found", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Try changing your filters or add a new transaction.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}

/* ---------------- TRANSACTION DETAILS BOTTOM SHEET ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailsBottomSheet(
    transaction: Transaction, 
    onDismiss: () -> Unit, 
    onEdit: () -> Unit, 
    onDelete: () -> Unit
) {
    val isIncome = transaction.type == "income"
    val amountColor = if (isIncome) Color(0xFF4CAF50) else Color(0xFFFF5252)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            // Header
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(amountColor.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Icon(getTransactionIcon(transaction.category), null, tint = amountColor, modifier = Modifier.size(28.dp))
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(transaction.category, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Amount Banner
            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(amountColor.copy(alpha = 0.08f)).padding(24.dp), contentAlignment = Alignment.Center) {
                Text((if (isIncome) "+" else "-") + formatTransactionAmount(transaction.amount, transaction.currency), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, color = amountColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(modifier = Modifier.height(32.dp))
            
            // Details
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                TransactionDetailRow(Icons.Default.CalendarToday, "Date", transaction.date.ifEmpty { txnToDisplayDate(transaction) })
                if (transaction.time.isNotEmpty()) TransactionDetailRow(Icons.Default.Schedule, "Time", transaction.time)
                transaction.source?.let { TransactionDetailRow(Icons.Default.AccountBalanceWallet, "Source", it) }
                if (transaction.note.isNotEmpty()) TransactionDetailRow(Icons.Default.Notes, "Note", transaction.note)
            }

            Spacer(modifier = Modifier.height(40.dp))
            
            // Actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = onEdit, 
                    modifier = Modifier.weight(1f).height(56.dp), 
                    shape = RoundedCornerShape(16.dp), 
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.Edit, null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Edit", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Button(
                    onClick = onDelete, 
                    modifier = Modifier.weight(1f).height(56.dp), 
                    shape = RoundedCornerShape(16.dp), 
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
fun TransactionDetailRow(icon: ImageVector, label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

fun getTransactionIcon(category: String): ImageVector {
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
        "groceries" -> Icons.Default.ShoppingBasket
        "fuel", "gas" -> Icons.Default.LocalGasStation
        "clothing" -> Icons.Default.Checkroom
        "personal care" -> Icons.Default.Face
        "insurance" -> Icons.Default.Security
        "fitness", "gym" -> Icons.Default.FitnessCenter
        "pet" -> Icons.Default.Pets
        "charity", "donation" -> Icons.Default.VolunteerActivism
        "subscription" -> Icons.Default.Subscriptions
        "maintenance" -> Icons.Default.Build
        "taxes" -> Icons.Default.Gavel
        "coffee", "cafe" -> Icons.Default.LocalCafe
        "mobile", "phone" -> Icons.Default.PhoneAndroid
        "internet" -> Icons.Default.Wifi
        "water" -> Icons.Default.WaterDrop
        else -> Icons.Default.Category
    }
}
