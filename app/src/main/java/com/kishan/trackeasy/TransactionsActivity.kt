package com.kishan.trackeasy

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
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

/* ---------------- DATE UTILITY FUNCTIONS ---------------- */
fun parseDateStringToDate(dateStr: String?): Date? {
    if (dateStr.isNullOrBlank()) return null
    val patterns = listOf(
        "dd MMM yyyy", "dd MMMM yyyy", "dd/MM/yyyy",
        "yyyy-MM-dd", "MM/dd/yyyy", "dd-MM-yyyy"
    )
    for (p in patterns) {
        try {
            val sdf = SimpleDateFormat(p, Locale.getDefault())
            sdf.isLenient = false
            return sdf.parse(dateStr)
        } catch (e: Exception) { }
    }
    return null
}

fun txnToMonthLabel(txn: Transaction): String? {
    parseDateStringToDate(txn.date)?.let {
        return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(it)
    }
    if (txn.createdAt > 0L) {
        return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(txn.createdAt))
    }
    return null
}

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

fun txnToDisplayDate(txn: Transaction): String {
    parseDateStringToDate(txn.date)?.let {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(it)
    }
    if (txn.createdAt > 0L) {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(txn.createdAt))
    }
    return txn.date.ifEmpty { "N/A" }
}

private fun formatTransactionAmount(amount: Double, currency: String): String {
    return if (amount % 1.0 < 0.001) {
        String.format(Locale.getDefault(), "$currency%,.0f", amount)
    } else {
        String.format(Locale.getDefault(), "$currency%,.2f", amount)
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

data class FilterOption(
    val name: String,
    val icon: ImageVector
)

/* ---------------- ACTIVITY ---------------- */
class TransactionsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
                    TransactionLoadingScreen(walletColor)
                } else {
                    TransactionsMainScreen(
                        currency = currency,
                        walletColor = walletColor,
                        onBack = { finish() }
                    )
                }
            }
        }
    }
}

@Composable
fun TransactionLoadingScreen(walletColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = walletColor,
                strokeWidth = 3.dp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Loading transactions...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/* ---------------- MAIN SCREEN ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsMainScreen(currency: String, walletColor: Color, onBack: () -> Unit) {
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

    var selectedMonthLabel by remember { mutableStateOf<String?>(null) }
    var selectedYearLabel by remember { mutableStateOf<String?>(null) }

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
                        if (error != null) return@addSnapshotListener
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
                            } catch (ex: Exception) { null }
                        } ?: emptyList()
                        incomes = list
                        transactions = (incomes + expenses)
                            .filter { it.createdAt > 0L || it.date.isNotBlank() }
                            .sortedByDescending { parseDateStringToDate(it.date)?.time ?: it.createdAt }
                        isLoading = false
                    }
            } catch (ex: Exception) { }

            try {
                expenseListener = firestore.collection("users")
                    .document(uid)
                    .collection("expenses")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) return@addSnapshotListener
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
                            } catch (ex: Exception) { null }
                        } ?: emptyList()
                        expenses = list
                        transactions = (incomes + expenses)
                            .filter { it.createdAt > 0L || it.date.isNotBlank() }
                            .sortedByDescending { parseDateStringToDate(it.date)?.time ?: it.createdAt }
                        isLoading = false
                    }
            } catch (ex: Exception) { }

            onDispose {
                try { incomeListener?.remove() } catch (e: Exception) { }
                try { expenseListener?.remove() } catch (e: Exception) { }
            }
        }
    }

    val filteredList = remember(transactions, filter, selectedMonthLabel, selectedYearLabel) {
        when {
            filter == "Income" -> transactions.filter { it.type == "income" }
            filter == "Expense" -> transactions.filter { it.type == "expense" }
            filter.startsWith("Month:") -> {
                val label = filter.removePrefix("Month:")
                transactions.filter { txn -> txnToMonthLabel(txn) == label }
            }
            filter.startsWith("Year:") -> {
                val label = filter.removePrefix("Year:")
                transactions.filter { txn -> txnToYearLabel(txn) == label }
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
                    Text(
                        "Transactions",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(40.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(8.dp)) }

            item {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + expandVertically()
                ) {
                    TransactionSummaryCard(
                        filter = when {
                            filter.startsWith("Month:") -> filter.removePrefix("Month:")
                            filter.startsWith("Year:") -> filter.removePrefix("Year:")
                            else -> filter
                        },
                        income = filteredIncome,
                        expense = filteredExpense,
                        balance = filteredBalance,
                        transactionCount = filteredList.size,
                        currency = currency,
                        walletColor = walletColor
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                TransactionFilterBar(
                    selectedFilter = filter,
                    onFilterChange = { newFilter ->
                        filter = newFilter
                        when {
                            newFilter.startsWith("Month:") -> {
                                selectedMonthLabel = newFilter.removePrefix("Month:")
                                selectedYearLabel = null
                            }
                            newFilter.startsWith("Year:") -> {
                                selectedYearLabel = newFilter.removePrefix("Year:")
                                selectedMonthLabel = null
                            }
                            else -> {
                                selectedMonthLabel = null
                                selectedYearLabel = null
                            }
                        }
                    },
                    walletColor = walletColor,
                    transactions = transactions,
                    selectedMonthLabel = selectedMonthLabel,
                    selectedYearLabel = selectedYearLabel
                )
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }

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
                                color = walletColor,
                                strokeWidth = 3.dp
                            )
                        }
                    }
                }
                filteredList.isEmpty() -> {
                    item {
                        TransactionEmptyState(filter = filter, walletColor = walletColor)
                    }
                }
                else -> {
                    val groupedTransactions = filteredList.groupBy { txnToDisplayDate(it) }

                    groupedTransactions.forEach { (date, txnList) ->
                        item { TransactionDateHeader(date = date) }
                        items(
                            items = txnList,
                            key = { it.id }
                        ) { txn ->
                            EnhancedTransactionCard(
                                transaction = txn,
                                onClick = { selectedTransaction = txn }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(80.dp)) }
        }

        selectedTransaction?.let { txn ->
            TransactionDetailsDialog(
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

/* ---------------- TRANSACTION SUMMARY CARD (Similar to Goal's Overall Progress) ---------------- */
@Composable
fun TransactionSummaryCard(
    filter: String,
    income: Double,
    expense: Double,
    balance: Double,
    transactionCount: Int,
    currency: String,
    walletColor: Color
) {
    val balanceColor = if (balance >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252)
    val savingsRate = if (income > 0) ((income - expense) / income * 100).coerceIn(0.0, 100.0) else 0.0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(24.dp),
                spotColor = walletColor.copy(alpha = 0.3f)
            ),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            walletColor.copy(alpha = 0.12f),
                            walletColor.copy(alpha = 0.06f),
                            walletColor.copy(alpha = 0.02f)
                        )
                    )
                )
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = walletColor.copy(alpha = 0.06f),
                    radius = size.width * 0.3f,
                    center = Offset(size.width * 1.1f, -size.height * 0.15f)
                )
                drawCircle(
                    color = walletColor.copy(alpha = 0.04f),
                    radius = size.width * 0.2f,
                    center = Offset(-size.width * 0.05f, size.height * 0.85f)
                )
            }

            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(walletColor.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Receipt,
                                contentDescription = null,
                                tint = walletColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column {
                            Text(
                                when (filter) {
                                    "All" -> "All Transactions"
                                    "Income" -> "Income Summary"
                                    "Expense" -> "Expense Summary"
                                    else -> filter
                                },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "$transactionCount ${if (transactionCount == 1) "transaction" else "transactions"}",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (filter != "All") {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = walletColor.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.FilterList,
                                    contentDescription = null,
                                    tint = walletColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    "Filtered",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = walletColor
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            if (filter == "All") "Net Balance" else "Net Amount",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            formatTransactionAmount(balance, currency),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = balanceColor,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (filter == "All" && income > 0) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "Savings Rate",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "${savingsRate.toInt()}%",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    savingsRate >= 50 -> Color(0xFF4CAF50)
                                    savingsRate >= 20 -> Color(0xFFFFA726)
                                    else -> Color(0xFFFF5252)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TransactionSummaryRow(
                        label = "Total Income",
                        amount = income,
                        currency = currency,
                        color = Color(0xFF4CAF50),
                        icon = Icons.Default.ArrowUpward
                    )

                    TransactionSummaryRow(
                        label = "Total Expense",
                        amount = expense,
                        currency = currency,
                        color = Color(0xFFE53935),
                        icon = Icons.Default.ArrowDownward
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                    )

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
                                    .background(balanceColor.copy(alpha = 0.15f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.AccountBalanceWallet,
                                    null,
                                    tint = balanceColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                "Status",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (balance >= 0) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF4CAF50),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                if (balance >= 0) "Positive" else "Negative",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = balanceColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TransactionSummaryRow(
    label: String,
    amount: Double,
    currency: String,
    color: Color,
    icon: ImageVector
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
                    .background(color.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            formatTransactionAmount(amount, currency),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/* ---------------- FILTER BAR ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionFilterBar(
    selectedFilter: String,
    onFilterChange: (String) -> Unit,
    walletColor: Color,
    transactions: List<Transaction>,
    selectedMonthLabel: String?,
    selectedYearLabel: String?
) {
    val filters = listOf(
        FilterOption("All", Icons.Default.List),
        FilterOption("Income", Icons.Default.TrendingUp),
        FilterOption("Expense", Icons.Default.TrendingDown),
        FilterOption("Month", Icons.Default.CalendarMonth),
        FilterOption("Year", Icons.Default.CalendarToday)
    )

    val monthFormatter = SimpleDateFormat("MMM yyyy", Locale.getDefault())
    val availableMonthLabels = remember(transactions) {
        transactions.mapNotNull { txn ->
            try {
                txn.date.takeIf { it.isNotBlank() }?.let { dStr ->
                    parseDateStringToDate(dStr)?.let { monthFormatter.format(it) }
                } ?: run {
                    if (txn.createdAt > 0L) monthFormatter.format(Date(txn.createdAt)) else null
                }
            } catch (e: Exception) { null }
        }.distinct().sortedWith(compareByDescending { label ->
            runCatching { monthFormatter.parse(label)?.time ?: 0L }.getOrDefault(0L)
        })
    }

    val availableYears = remember(transactions) {
        transactions.mapNotNull { txn ->
            try {
                txn.date.takeIf { it.isNotBlank() }?.let { dStr ->
                    parseDateStringToDate(dStr)?.let {
                        Calendar.getInstance().apply { time = it }.get(Calendar.YEAR)
                    }
                } ?: run {
                    if (txn.createdAt > 0L) {
                        Calendar.getInstance().apply { timeInMillis = txn.createdAt }.get(Calendar.YEAR)
                    } else null
                }
            } catch (e: Exception) { null }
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
                            "Month" -> { showMonthMenu = true; onFilterChange("Month") }
                            "Year" -> { showYearMenu = true; onFilterChange("Year") }
                            else -> { onFilterChange(filterOption.name); showMonthMenu = false; showYearMenu = false }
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
                        Icon(filterOption.icon, null, modifier = Modifier.size(18.dp))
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

                if (filterOption.name == "Month") {
                    DropdownMenu(expanded = showMonthMenu, onDismissRequest = { showMonthMenu = false }) {
                        if (availableMonthLabels.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No months available") },
                                onClick = { showMonthMenu = false }
                            )
                        } else {
                            availableMonthLabels.forEach { monthLabel ->
                                DropdownMenuItem(
                                    text = { Text(monthLabel) },
                                    onClick = { onFilterChange("Month:$monthLabel"); showMonthMenu = false }
                                )
                            }
                        }
                    }
                }

                if (filterOption.name == "Year") {
                    DropdownMenu(expanded = showYearMenu, onDismissRequest = { showYearMenu = false }) {
                        if (availableYears.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No years available") },
                                onClick = { showYearMenu = false }
                            )
                        } else {
                            availableYears.forEach { year ->
                                DropdownMenuItem(
                                    text = { Text(year.toString()) },
                                    onClick = { onFilterChange("Year:$year"); showYearMenu = false }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ---------------- TRANSACTION CARD ---------------- */
@Composable
fun EnhancedTransactionCard(
    transaction: Transaction,
    onClick: () -> Unit
) {
    val isIncome = transaction.type == "income"
    val amountColor = if (isIncome) Color(0xFF4CAF50) else Color(0xFFFF5252)
    val icon = getTransactionIcon(transaction.category)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(3.dp, RoundedCornerShape(20.dp), spotColor = amountColor.copy(alpha = 0.2f)),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier.background(
                Brush.horizontalGradient(
                    colors = listOf(
                        amountColor.copy(alpha = 0.08f),
                        amountColor.copy(alpha = 0.03f)
                    )
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .shadow(3.dp, CircleShape)
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    amountColor.copy(alpha = 0.25f),
                                    amountColor.copy(alpha = 0.15f)
                                )
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = amountColor, modifier = Modifier.size(28.dp))
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = transaction.category,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.CalendarToday,
                            null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = transaction.date.ifEmpty { txnToDisplayDate(transaction) },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (transaction.note.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = transaction.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = (if (isIncome) "+" else "-") + formatTransactionAmount(transaction.amount, transaction.currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = amountColor,
                        fontSize = 17.sp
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
}

/* ---------------- DATE HEADER ---------------- */
@Composable
fun TransactionDateHeader(date: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        )
    }
}

/* ---------------- EMPTY STATE ---------------- */
@Composable
fun TransactionEmptyState(filter: String, walletColor: Color) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 32.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                walletColor.copy(alpha = 0.15f),
                                walletColor.copy(alpha = 0.05f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (filter) {
                        "Income" -> Icons.Default.TrendingUp
                        "Expense" -> Icons.Default.TrendingDown
                        else -> Icons.Outlined.Receipt
                    },
                    contentDescription = null,
                    modifier = Modifier.size(50.dp),
                    tint = walletColor
                )
            }

            Text(
                text = when (filter) {
                    "Income" -> "No Income Transactions"
                    "Expense" -> "No Expense Transactions"
                    else -> "No Transactions Yet"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Text(
                text = when (filter) {
                    "Income" -> "Add your first income to start tracking"
                    "Expense" -> "Add your first expense to start tracking"
                    else -> "Your transactions will appear here"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
        }
    }
}

/* ---------------- TRANSACTION DETAILS DIALOG ---------------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailsDialog(
    transaction: Transaction,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isIncome = transaction.type == "income"
    val amountColor = if (isIncome) Color(0xFF4CAF50) else Color(0xFFFF5252)

    AlertDialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(amountColor.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                getTransactionIcon(transaction.category),
                                null,
                                tint = amountColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = transaction.category,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, "Close", modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = amountColor.copy(alpha = 0.1f))
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = (if (isIncome) "+" else "-") + formatTransactionAmount(transaction.amount, transaction.currency),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = amountColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TransactionDetailRow(Icons.Default.CalendarToday, "Date", transaction.date.ifEmpty { txnToDisplayDate(transaction) })
                    if (transaction.time.isNotEmpty()) {
                        TransactionDetailRow(Icons.Default.Schedule, "Time", transaction.time)
                    }
                    transaction.source?.let {
                        TransactionDetailRow(Icons.Default.AccountBalanceWallet, "Source", it)
                    }
                    if (transaction.note.isNotEmpty()) {
                        TransactionDetailRow(Icons.Default.Notes, "Note", transaction.note)
                    }
                    TransactionDetailRow(
                        if (isIncome) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        "Type",
                        transaction.type.replaceFirstChar { it.uppercase() }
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
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                    Button(
                        onClick = onDelete,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }
}

@Composable
fun TransactionDetailRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

/* ---------------- HELPER FUNCTIONS ---------------- */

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
        "dining out", "restaurant" -> Icons.Default.Restaurant
        "coffee", "cafe" -> Icons.Default.LocalCafe
        "mobile", "phone" -> Icons.Default.PhoneAndroid
        "internet" -> Icons.Default.Wifi
        "water" -> Icons.Default.WaterDrop
        else -> Icons.Default.Category
    }
}