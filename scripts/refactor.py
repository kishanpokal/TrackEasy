import codecs
import re

file_path = r'c:\Users\kisha\AndroidStudioProjects\TrackEasy\app\src\main\java\com\kishan\trackeasy\AnalyticsActivity.kt'

with codecs.open(file_path, 'r', 'utf-8') as f:
    text = f.read()

# Remove the legacy calculation methods correctly
text = re.sub(r'fun calculateAnalytics[\s\S]*?(?=\s*/\* ============================================\s*\* MAIN ANALYTICS SCREEN)', '', text)

# Rewrite AnalyticsScreen signature and body to use ViewModel
new_screen = """@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
        currency: String,
        walletColor: Color,
        themeViewModel: ThemeViewModel,
        onBack: () -> Unit,
        viewModel: AnalyticsViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    val uiState by viewModel.uiState.collectAsState()
    val timeRange by viewModel.timeRange.collectAsState()

    var showResetDialog by remember { mutableStateOf(false) }
    var selectedLabel by remember { mutableStateOf<String?>(null) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var selectedBarCategory by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currency, walletColor) {
        viewModel.loadData(currency, walletColor)
    }

    LaunchedEffect(uiState.trendSeries, uiState.monthlyTotals) {
        if (selectedLabel == null && uiState.trendSeries.isNotEmpty() && uiState.monthlyTotals.isNotEmpty()) {
            selectedLabel = uiState.trendSeries.lastOrNull()?.first ?: uiState.monthlyTotals.lastOrNull()?.first
        }
    }

    // Main scaffold with top bar and bottom navigation
"""

text = re.sub(r'@OptIn\(ExperimentalMaterial3Api::class\)\s*@Composable\s*fun AnalyticsScreen\([\s\S]*?// Main scaffold with top bar and bottom navigation\n', new_screen, text)

with codecs.open(file_path, 'w', 'utf-8') as f:
    f.write(text)
