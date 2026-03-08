import codecs
import re

file_path = r'c:\Users\kisha\AndroidStudioProjects\TrackEasy\app\src\main\java\com\kishan\trackeasy\AnalyticsActivity.kt'

with codecs.open(file_path, 'r', 'utf-8') as f:
    text = f.read()

# 1. Update the call
text = text.replace('DateDetailDialog(', 'DateDetailBottomSheet(')

# 2. Update the definition
new_def = """@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DateDetailBottomSheet(
        date: LocalDate,
        summary: DailyTransactionSummary?,
        currency: String,
        walletColor: Color,
        onDismiss: () -> Unit
) {
    if (summary == null) {
        onDismiss()
        return
    }
    val dateFormatter = DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy")
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF1E1E24), // Dark themed sheet
        dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(walletColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = walletColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column {
                        Text(
                            date.format(dateFormatter),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            "${summary.transactionCount} transactions",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Gray
                        )
                    }
                }
            }
            
            HorizontalDivider(color = Color.DarkGray)

            // Stats Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Income Card
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF4CAF50).copy(alpha = 0.1f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ArrowUpward, tint = Color(0xFF4CAF50), contentDescription = null, modifier = Modifier.size(24.dp))
                        Text(formatCurrency(summary.totalIncome, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF4CAF50))
                        Text("Income", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                }

                // Expense Card
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFF5252).copy(alpha = 0.1f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ArrowDownward, tint = Color(0xFFFF5252), contentDescription = null, modifier = Modifier.size(24.dp))
                        Text(formatCurrency(summary.totalExpense, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFFFF5252))
                        Text("Expense", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                }
            }

            // Net Amount
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = if (summary.netAmount >= 0) Color(0xFF4CAF50).copy(alpha = 0.1f) else Color(0xFFFF5252).copy(alpha = 0.1f)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (summary.netAmount >= 0) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                            contentDescription = null,
                            tint = if (summary.netAmount >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252),
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            "Net ${if (summary.netAmount >= 0) "Profit" else "Loss"}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                    Text(
                        formatCurrency(kotlin.math.abs(summary.netAmount), currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (summary.netAmount >= 0) Color(0xFF4CAF50) else Color(0xFFFF5252)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
"""

text = re.sub(r'fun DateDetailDialog\([\s\S]*?(?=\n/\* ============================================\n \* ANALYTICS CONTENT)', new_def, text)

with codecs.open(file_path, 'w', 'utf-8') as f:
    f.write(text)
