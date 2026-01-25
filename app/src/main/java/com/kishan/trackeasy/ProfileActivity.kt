package com.kishan.trackeasy

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import kotlinx.coroutines.tasks.await
//import org.apache.poi.xssf.usermodel.XSSFWorkbook
//import com.itextpdf.text.Document
//import com.itextpdf.text.Paragraph
//import com.itextpdf.text.pdf.PdfPTable
//import com.itextpdf.text.pdf.PdfWriter
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext

data class ExpenseItem(
    val date: String,
    val category: String?,
    val amount: Double,
    val note: String?
)

class ProfileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // IMMERSIVE MODE: Hide navigation bar + status bar (same as TransactionsActivity)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars()) // Hides both status & nav bar

        setContent {
            var userTheme by remember { mutableStateOf("light") }
            var currency by remember { mutableStateOf("₹") }
            var walletColor by remember { mutableStateOf("#4CAF50") }
            var settingsLoaded by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                try {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    if (uid != null) {
                        val doc = FirebaseFirestore.getInstance()
                            .document("users/$uid")
                            .get()
                            .await()
                        if (doc.exists()) {
                            currency = doc.getString("currency") ?: "₹"
                            userTheme = doc.getString("theme") ?: "light"
                            walletColor = doc.getString("walletColor") ?: "#4CAF50"
                        }
                    }
                } catch (e: Exception) {
                    Log.e("ProfileActivity", "Settings load failed", e)
                } finally {
                    settingsLoaded = true
                }
            }

            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    FirebaseFirestore.getInstance()
                        .document("users/$uid")
                        .addSnapshotListener { doc, _ ->
                            if (doc != null && doc.exists()) {
                                userTheme = doc.getString("theme") ?: userTheme
                                currency = doc.getString("currency") ?: currency
                                walletColor = doc.getString("walletColor") ?: walletColor
                            }
                        }
                }
            }

            if (!settingsLoaded) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                TrackEasyTheme(
                    themeMode = if (userTheme == "dark") ThemeMode.DARK else ThemeMode.LIGHT
                ) {
                    ProfileScreen(
                        currency = currency,
                        isDarkMode = userTheme == "dark",
                        walletColor = try {
                            Color(walletColor.toColorInt())
                        } catch (_: Exception) {
                            Color(0xFF4CAF50)
                        }
                    )
                }
            }
        }
    }

    // Restore system bars when leaving the activity
    override fun onDestroy() {
        super.onDestroy()
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        } catch (e: Exception) {
            Log.w("ProfileActivity", "Failed to restore system bars: ${e.message}")
        }
    }
}

// ──────────────────────────────── REST OF YOUR CODE (UNCHANGED) ────────────────────────────────

private fun getExpenseDisplayDate(doc: com.google.firebase.firestore.DocumentSnapshot): String {
    val dateStr = doc.getString("date")
    if (!dateStr.isNullOrBlank()) return dateStr.trim()

    val ts = doc.getTimestamp("createdAt")
    if (ts != null) {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(ts.toDate())
    }

    val raw = doc.get("createdAt")
    return try {
        when (raw) {
            is Number -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(raw.toLong()))
            is String -> raw
            else -> "Unknown Date"
        }
    } catch (e: Exception) {
        "Unknown Date"
    }
}

private fun getMonthAbbreviation(dateString: String): String {
    val formats = arrayOf("dd MMM yyyy", "dd MMMM yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "MMM dd, yyyy")
    for (f in formats) {
        try {
            val date = SimpleDateFormat(f, Locale.getDefault()).parse(dateString)
            if (date != null) {
                return SimpleDateFormat("MMM", Locale.getDefault()).format(date)
            }
        } catch (e: Exception) { }
    }
    val months = listOf("Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sept","Oct","Nov","Dec")
    months.forEach { m -> if (dateString.contains(m, ignoreCase = true)) return m }
    return "Unknown"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(currency: String, isDarkMode: Boolean, walletColor: Color) {
    val context = LocalContext.current
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val db = FirebaseFirestore.getInstance()

    var nickname by remember { mutableStateOf("User") }
    var email by remember { mutableStateOf("Not set") }
    var totalSpend by remember { mutableStateOf(0.0) }
    var expenseData by remember { mutableStateOf(listOf<Pair<String, Double>>()) }
    var monthDetails by remember { mutableStateOf<Map<String, List<ExpenseItem>>>(emptyMap()) }

//    var pendingExport by remember { mutableStateOf<String?>(null) }
//    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
//        uri?.let {
//            when (pendingExport) {
//                "pdf" -> writePdf(context, uri, nickname, expenseData, totalSpend, currency)
//                "excel" -> writeExcel(context, uri, nickname, expenseData, totalSpend, currency)
//            }
//            pendingExport = null
//        }
//    }

    LaunchedEffect(uid) {
        if (uid.isEmpty()) {
            Log.w("Profile", "No signed-in user when loading profile.")
            Toast.makeText(context, "Sign in to view profile", Toast.LENGTH_SHORT).show()
            return@LaunchedEffect
        }

        try {
            val userDoc = db.document("users/$uid").get().await()
            nickname = userDoc.getString("nickname") ?: "User"
            email = FirebaseAuth.getInstance().currentUser?.email ?: "Not set"

            val snapshot = db.collection("users").document(uid)
                .collection("expenses")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .await()

            var sum = 0.0
            val monthlyTotals = linkedMapOf<String, Double>()
            val monthlyDetails = mutableMapOf<String, MutableList<ExpenseItem>>()

            for (doc in snapshot.documents) {
                val amount = doc.getDouble("amount") ?: (doc.getLong("amount")?.toDouble() ?: 0.0)
                sum += amount

                val dateStr = getExpenseDisplayDate(doc)
                val monthKey = getMonthAbbreviation(dateStr)

                val category = doc.getString("category")
                val note = doc.getString("note")

                monthlyTotals[monthKey] = (monthlyTotals[monthKey] ?: 0.0) + amount
                monthlyDetails.getOrPut(monthKey) { mutableListOf() }
                    .add(ExpenseItem(dateStr, category, amount, note))
            }

            val monthOrder = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
            val sortedData = monthlyTotals.toList()
                .sortedBy { (monthKey, _) ->
                    val datesInMonth = monthlyDetails[monthKey]?.mapNotNull { item ->
                        val formats = arrayOf("dd MMM yyyy", "dd MMMM yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "MMM dd, yyyy")
                        formats.firstNotNullOfOrNull { format ->
                            try { SimpleDateFormat(format, Locale.getDefault()).parse(item.date) } catch (e: Exception) { null }
                        }
                    } ?: emptyList()
                    datesInMonth.minOrNull()?.time ?: Long.MAX_VALUE
                }

            totalSpend = sum
            expenseData = sortedData
            monthDetails = monthlyDetails.mapValues { it.value.sortedByDescending { it.date } }

        } catch (e: Exception) {
            val msg = e.message ?: e.toString()
            Log.e("Profile", "Load failed: $msg", e)
            if (msg.contains("permission", ignoreCase = true) || msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
                Toast.makeText(context, "Permission denied while reading expenses — check your Firestore rules.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Error: $msg", Toast.LENGTH_LONG).show()
            }
        }
    }

    var showLogoutDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Profile", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { (context as? Activity)?.finish() }) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }) {
                        Icon(Icons.Default.Settings, "Settings")
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets(0.dp)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ... (your entire beautiful UI remains exactly the same)
            // Header + avatar area with wallet color
            Box(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                walletColor.copy(alpha = 0.8f),
                                walletColor.copy(alpha = 0.6f)
                            )
                        )
                    )
                }

                Column(modifier = Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val scale by rememberInfiniteTransition(label = "").animateFloat(
                        initialValue = 1f,
                        targetValue = 1.05f,
                        animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse), label = ""
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(120.dp)
                            .scale(scale)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        walletColor,
                                        walletColor.copy(alpha = 0.7f)
                                    )
                                )
                            )
                            .border(2.dp, if (isDarkMode) Color.White.copy(0.3f) else Color.White.copy(0.5f), CircleShape)
                    ) {
                        Text(nickname.firstOrNull()?.uppercaseChar().toString(), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(nickname, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Email, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(email, fontSize = 16.sp, color = Color.White)
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).offset(y = (-32).dp)) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = if (isDarkMode) Color(0xFF1F2937) else Color.White)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Spending Summary", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Icon(Icons.Default.TrendingUp, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(20.dp))

                        Box(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (isDarkMode) Color(0xFF374151).copy(0.5f) else Color(0xFFEFF6FF).copy(0.5f))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$currency${String.format(Locale.getDefault(), "%,.0f", totalSpend)}", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("Total Spend (Lifetime)", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                        }

                        Spacer(Modifier.height(24.dp))

                        if (expenseData.isNotEmpty()) {
                            Text("Monthly Expenses", fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 12.dp))
                            MonthlyExpenseChart(data = expenseData, details = monthDetails, currency = currency, isDarkMode = isDarkMode, walletColor = walletColor)
                        } else {
                            EmptyChartPlaceholder(isDarkMode)
                        }
                    }
                }

//                Spacer(Modifier.height(24.dp))

//                Text("Quick Actions", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(bottom = 16.dp))
//                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
//                    EnhancedActionCard(
//                        title = "Export PDF", icon = Icons.Default.PictureAsPdf,
//                        color = Color(0xFFE57373), isDarkMode = isDarkMode, modifier = Modifier.weight(1f)
//                    ) {
//                        pendingExport = "pdf"
//                        exportLauncher.launch("TrackEasy_Expenses_${nickname}.pdf")
//                    }
//                    EnhancedActionCard(
//                        title = "Export Excel", icon = Icons.Default.Description,
//                        color = Color(0xFF60A5FA), isDarkMode = isDarkMode, modifier = Modifier.weight(1f)
//                    ) {
//                        pendingExport = "excel"
//                        exportLauncher.launch("TrackEasy_Expenses_${nickname}.xlsx")
//                    }
//                }

                Spacer(Modifier.height(32.dp))

                Button(
                    onClick = { showLogoutDialog = true },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE74C3C)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ExitToApp, null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("Logout", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Confirm Logout") },
            text = { Text("Are you sure you want to log out?") },
            confirmButton = {
                TextButton(onClick = {
                    FirebaseAuth.getInstance().signOut()
                    context.startActivity(Intent(context, LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    (context as? Activity)?.finishAffinity()
                }) {
                    Text("Logout", color = Color(0xFFE74C3C))
                }
            },
            dismissButton = { TextButton(onClick = { showLogoutDialog = false }) { Text("Cancel") } }
        )
    }
}

// ... (All your composables: EnhancedActionCard, MonthlyExpenseChart, EmptyChartPlaceholder, writePdf, writeExcel remain 100% the same)

@Composable
fun EnhancedActionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    isDarkMode: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.height(100.dp).clip(RoundedCornerShape(16.dp)).clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = if (isDarkMode) Color(0xFF1F2937) else Color.White),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = title, tint = color, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyExpenseChart(
    data: List<Pair<String, Double>>,
    details: Map<String, List<ExpenseItem>>,
    currency: String,
    isDarkMode: Boolean,
    walletColor: Color
) {
    var selectedMonth by remember { mutableStateOf<String?>(null) }
    var selectedIndex by remember { mutableStateOf(-1) }

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isDarkMode) Color(0xFF1F2937) else Color(0xFFEFF6FF))
                .padding(16.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(data) {
                        detectTapGestures { offset ->
                            val effectiveDataCount = if (data.size == 1) 3 else data.size
                            val barWidth = size.width / (effectiveDataCount * 1.5f)
                            val spacing = barWidth / 2f

                            data.forEachIndexed { index, (month, _) ->
                                val xStart = if (data.size == 1) {
                                    (size.width - barWidth) / 2f
                                } else {
                                    index * (barWidth + spacing) + spacing / 2
                                }
                                val xEnd = xStart + barWidth
                                if (offset.x in xStart..xEnd) {
                                    selectedMonth = month
                                    selectedIndex = index
                                }
                            }
                        }
                    }
            ) {
                val maxVal = (data.maxOfOrNull { it.second } ?: 1.0).toFloat()
                val effectiveDataCount = if (data.size == 1) 3 else data.size
                val barWidth = size.width / (effectiveDataCount * 1.5f)
                val spacing = barWidth / 2f

                for (i in 0..4) {
                    val y = size.height * (1 - i / 4f)
                    drawLine(Color.Gray.copy(alpha = if (isDarkMode) 0.18f else 0.12f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }

                data.forEachIndexed { index, (_, value) ->
                    val barHeight = if (maxVal == 0f) 0f else (value / maxVal * size.height * 0.85f).toFloat()

                    val x = if (data.size == 1) {
                        (size.width - barWidth) / 2f
                    } else {
                        index * (barWidth + spacing) + spacing / 2
                    }

                    val isSelected = index == selectedIndex

                    val brush = if (isSelected)
                        Brush.verticalGradient(listOf(walletColor, walletColor.copy(alpha = 0.7f)))
                    else
                        Brush.verticalGradient(listOf(walletColor.copy(alpha = 0.8f), walletColor.copy(alpha = 0.6f)))

                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(x, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6.dp.toPx())
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            data.forEach { (month, _) ->
                Text(month, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDarkMode) 0.7f else 0.8f), modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
            }
        }

        selectedMonth?.let { month ->
            ModalBottomSheet(
                onDismissRequest = { selectedMonth = null; selectedIndex = -1 },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = if (isDarkMode) Color(0xFF121212) else Color.White
            ) {
                val expenses = details[month].orEmpty().sortedBy { it.date }
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("$month Expenses", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { selectedMonth = null; selectedIndex = -1 }) { Text("Close") }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (expenses.isEmpty()) {
                        Text("No expenses recorded for $month.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    } else {
                        LazyColumn {
                            items(expenses) { item ->
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text(item.date, fontWeight = FontWeight.Medium)
                                            Text(item.category ?: "-", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("$currency${"%,.2f".format(item.amount)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            item.note?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
                                        }
                                    }
                                    Divider(modifier = Modifier.padding(top = 8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyChartPlaceholder(isDarkMode: Boolean) {
    Box(
        modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp))
            .background(if (isDarkMode) Color(0xFF1F2937) else Color(0xFFEFF6FF)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.BarChart, contentDescription = "No Data", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(8.dp))
            Text("No expense data available", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), fontSize = 14.sp)
        }
    }
}

//fun writePdf(context: android.content.Context, uri: Uri, nickname: String, data: List<Pair<String, Double>>, total: Double, currency: String) {
//    try {
//        context.contentResolver.openOutputStream(uri, "w")?.use { out ->
//            val doc = com.itextpdf.text.Document()
//            com.itextpdf.text.pdf.PdfWriter.getInstance(doc, out)
//            doc.open()
//            val boldFont = com.itextpdf.text.Font(com.itextpdf.text.Font.FontFamily.HELVETICA, 18f, com.itextpdf.text.Font.BOLD)
//            val normalFont = com.itextpdf.text.Font(com.itextpdf.text.Font.FontFamily.HELVETICA, 12f)
//
//            doc.add(com.itextpdf.text.Paragraph("Expense Report for $nickname\n\n", boldFont))
//            doc.add(com.itextpdf.text.Paragraph("Total Spend: $currency${"%,.2f".format(total)}\n\n", normalFont))
//
//            val table = com.itextpdf.text.pdf.PdfPTable(2)
//            table.widthPercentage = 100f
//            table.addCell("Month")
//            table.addCell("Amount")
//
//            data.forEach { (m, a) ->
//                table.addCell(m)
//                table.addCell("$currency${"%,.2f".format(a)}")
//            }
//            doc.add(table)
//            doc.close()
//        }
//        Toast.makeText(context, "PDF saved successfully!", Toast.LENGTH_LONG).show()
//    } catch (e: Exception) {
//        Log.e("PDF_EXPORT", "Failed to save PDF", e)
//        Toast.makeText(context, "PDF Error: ${e.message}", Toast.LENGTH_LONG).show()
//    }
//}

//fun writeExcel(context: android.content.Context, uri: Uri, nickname: String, data: List<Pair<String, Double>>, total: Double, currency: String) {
//    try {
//        context.contentResolver.openOutputStream(uri, "w")?.use { out ->
//            val workbook = XSSFWorkbook()
//            val sheet = workbook.createSheet("Expenses - $nickname")
//
//            val headerStyle = workbook.createCellStyle()
//            val font = workbook.createFont()
//            font.bold = true
//            headerStyle.setFont(font)
//
//            val header = sheet.createRow(0)
//            header.createCell(0).apply { setCellValue("Month"); cellStyle = headerStyle }
//            header.createCell(1).apply { setCellValue("Amount"); cellStyle = headerStyle }
//
//            data.forEachIndexed { i, (month, amount) ->
//                val row = sheet.createRow(i + 1)
//                row.createCell(0).setCellValue(month)
//                row.createCell(1).setCellValue(amount)
//            }
//
//            val totalRow = sheet.createRow(data.size + 2)
//            totalRow.createCell(0).setCellValue("TOTAL")
//            totalRow.createCell(1).setCellValue(total)
//
//            sheet.autoSizeColumn(0)
//            sheet.autoSizeColumn(1)
//
//            workbook.write(out)
//            workbook.close()
//        }
//        Toast.makeText(context, "Excel saved successfully!", Toast.LENGTH_LONG).show()
//    } catch (e: Exception) {
//        Log.e("EXCEL_EXPORT", "Failed to save Excel", e)
//        Toast.makeText(context, "Excel Error: ${e.message}", Toast.LENGTH_LONG).show()
//    }
//}