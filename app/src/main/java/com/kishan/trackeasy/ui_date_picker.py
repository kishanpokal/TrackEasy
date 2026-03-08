import codecs
import re

file_path = r'c:\Users\kisha\AndroidStudioProjects\TrackEasy\app\src\main\java\com\kishan\trackeasy\AnalyticsActivity.kt'

with codecs.open(file_path, 'r', 'utf-8') as f:
    text = f.read()

# Make sure imports are present
if "import androidx.compose.material3.DateRangePicker" not in text:
    text = text.replace("import androidx.compose.material3.*", "import androidx.compose.material3.*\nimport androidx.compose.material3.DateRangePicker\nimport androidx.compose.material3.rememberDateRangePickerState\nimport androidx.compose.material3.DatePickerDialog\nimport androidx.compose.material3.FilterChip")

# Remove old TimeRangeSelector if it exists
text = re.sub(r'@Composable\s*fun TimeRangeSelector\([\s\S]*?\}\s*\}\s*\}', '', text)

# Append new TimeRangeSelector
new_selector = """

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TimeRangeSelector(
    selectedRange: com.kishan.trackeasy.viewmodel.TimeRange,
    onRangeSelected: (com.kishan.trackeasy.viewmodel.TimeRange) -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val dateRangePickerState = androidx.compose.material3.rememberDateRangePickerState()

    if (showDatePicker) {
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showDatePicker = false
                    val start = dateRangePickerState.selectedStartDateMillis
                    val end = dateRangePickerState.selectedEndDateMillis
                    if (start != null && end != null) {
                        onRangeSelected(com.kishan.trackeasy.viewmodel.TimeRange.CUSTOM(start, end))
                    }
                }) {
                    Text("OK", color = Color.White)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            colors = androidx.compose.material3.DatePickerDefaults.colors(
                containerColor = Color(0xFF1E1E24)
            )
        ) {
            androidx.compose.material3.DateRangePicker(
                state = dateRangePickerState,
                modifier = Modifier.weight(1f)
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.End
    ) {
        androidx.compose.material3.FilterChip(
            selected = true,
            onClick = { showDatePicker = true },
            label = { 
                Text(
                    text = when (selectedRange) {
                        com.kishan.trackeasy.viewmodel.TimeRange.WEEKLY -> "This Week"
                        com.kishan.trackeasy.viewmodel.TimeRange.MONTHLY -> "This Month"
                        com.kishan.trackeasy.viewmodel.TimeRange.YEARLY -> "This Year"
                        is com.kishan.trackeasy.viewmodel.TimeRange.CUSTOM -> {
                            val sdf = java.text.SimpleDateFormat("MMM dd", java.util.Locale.getDefault())
                            "${sdf.format(java.util.Date(selectedRange.start))} - ${sdf.format(java.util.Date(selectedRange.end))}"
                        }
                        else -> "Select Date Range"
                    },
                    color = Color.White
                ) 
            },
            leadingIcon = {
                Icon(Icons.Default.DateRange, contentDescription = "Date Range", tint = Color.Gray)
            },
            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                containerColor = Color.DarkGray.copy(alpha = 0.5f),
                selectedContainerColor = Color.DarkGray.copy(alpha = 0.8f)
            ),
            border = androidx.compose.material3.FilterChipDefaults.filterChipBorder(
                borderColor = Color.Gray.copy(alpha = 0.5f),
                enabled = true, selected = true
            )
        )
    }
}
"""

text += new_selector

with codecs.open(file_path, 'w', 'utf-8') as f:
    f.write(text)
