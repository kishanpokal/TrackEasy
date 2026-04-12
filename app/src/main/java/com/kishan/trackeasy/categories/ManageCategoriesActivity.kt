package com.kishan.trackeasy.categories

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.data.CategoryRepository
import com.kishan.trackeasy.models.Category
import com.kishan.trackeasy.models.CategoryType
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.CategoryViewModel
import com.kishan.trackeasy.viewmodel.CategoryViewModelFactory
import kotlinx.coroutines.launch

class ManageCategoriesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge support like MainActivity
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val initialTabString = intent.getStringExtra("INITIAL_TAB") ?: "expense"
        val initialTabIndex = when (initialTabString.lowercase()) {
            "income" -> 1
            "goal" -> 2
            "budget" -> 3
            else -> 0
        }

        setContent {
            var userType by remember { mutableStateOf("normal") }
            var themeString by remember { mutableStateOf("light") }
            var isLoaded by remember { mutableStateOf(false) }

            // Using addSnapshotListener for LIVE theme and pro-status updates
            LaunchedEffect(Unit) {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    val listener = FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(uid)
                        .addSnapshotListener { snap, e ->
                            if (e != null) {
                                isLoaded = true
                                return@addSnapshotListener
                            }
                            if (snap != null && snap.exists()) {
                                userType = snap.getString("userType") ?: "normal"
                                themeString = snap.getString("theme") ?: "light"
                            }
                            isLoaded = true
                        }
                } else {
                    isLoaded = true
                }
            }

            val themeMode = when (themeString.lowercase()) {
                "dark" -> ThemeMode.DARK
                "amoled" -> ThemeMode.AMOLED
                else -> ThemeMode.LIGHT
            }

            TrackEasyTheme(themeMode = themeMode) {

                // Live System Bar Coloring matching MainActivity
                SideEffect {
                    @Suppress("DEPRECATION")
                    try {
                        val window = this@ManageCategoriesActivity.window
                        val opaqueNavColor = if (themeMode == ThemeMode.DARK || themeMode == ThemeMode.AMOLED)
                            Color(0xFF000000) else Color(0xFFFFFFFF)

                        window.navigationBarColor = android.graphics.Color.argb(
                            255,
                            (opaqueNavColor.red * 255).toInt(),
                            (opaqueNavColor.green * 255).toInt(),
                            (opaqueNavColor.blue * 255).toInt()
                        )

                        val lightIcons = (opaqueNavColor.red + opaqueNavColor.green + opaqueNavColor.blue) / 3f > 0.7f
                        val controller = WindowInsetsControllerCompat(window, window.decorView)
                        controller.isAppearanceLightNavigationBars = lightIcons
                    } catch (e: Exception) {
                        // ignore
                    }
                }

                if (isLoaded) {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
                    val repository = remember { CategoryRepository() }
                    val factory = remember { CategoryViewModelFactory(repository, uid, userType) }
                    val viewModel: CategoryViewModel = ViewModelProvider(this, factory)[CategoryViewModel::class.java]

                    ManageCategoriesRoot(
                        viewModel = viewModel,
                        userType = userType,
                        initialTabIndex = initialTabIndex,
                        onBack = { finish() }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(top = 80.dp)
                    ) {
                        repeat(5) {
                            com.kishan.trackeasy.ui.components.SettingsItemSkeleton()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageCategoriesRoot(
    viewModel: CategoryViewModel,
    userType: String,
    initialTabIndex: Int,
    onBack: () -> Unit
) {
    if (!userType.equals("pro", ignoreCase = true)) {
        ProUpsellScreen(onBack = onBack)
        return
    }

    val tabs = listOf(CategoryType.EXPENSE, CategoryType.INCOME, CategoryType.GOAL, CategoryType.BUDGET)
    val pagerState = rememberPagerState(initialPage = initialTabIndex) { tabs.size }
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(uiState.successMessage) {
        uiState.successMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    var showAddSheet by remember { mutableStateOf(false) }
    var categoryToEdit by remember { mutableStateOf<Category?>(null) }
    var categoryToDelete by remember { mutableStateOf<Category?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val isWideScreen = maxWidth > 600.dp
        val maxContentWidth = if (isWideScreen) 600.dp else maxWidth

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            "Manage Categories",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        categoryToEdit = null
                        showAddSheet = true
                    },
                    containerColor = Color(0xFFFF9800),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Category")
                }
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { padding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(modifier = Modifier.width(maxContentWidth).fillMaxHeight()) {
                    ScrollableTabRow(
                        selectedTabIndex = pagerState.currentPage,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        edgePadding = 16.dp,
                        divider = {
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        },
                        indicator = { tabPositions ->
                            SecondaryIndicator(
                                Modifier
                                    .tabIndicatorOffset(tabPositions[pagerState.currentPage])
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                                color = Color(0xFFFF9800),
                                height = 4.dp
                            )
                        }
                    ) {
                        tabs.forEachIndexed { index, type ->
                            Tab(
                                selected = pagerState.currentPage == index,
                                onClick = { coroutineScope.launch { pagerState.animateScrollToPage(index) } },
                                text = {
                                    Text(
                                        text = type.name.lowercase().replaceFirstChar { it.uppercase() },
                                        fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Medium,
                                        color = if (pagerState.currentPage == index) Color(0xFFFF9800) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val categories by when (tabs[page]) {
                            CategoryType.EXPENSE -> viewModel.expenseCategories.collectAsStateWithLifecycle()
                            CategoryType.INCOME -> viewModel.incomeCategories.collectAsStateWithLifecycle()
                            CategoryType.GOAL -> viewModel.goalCategories.collectAsStateWithLifecycle()
                            CategoryType.BUDGET -> viewModel.budgetCategories.collectAsStateWithLifecycle()
                        }

                        if (categories.isEmpty()) {
                            EmptyCategoryState(type = tabs[page].name.lowercase().replaceFirstChar { it.uppercase() })
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                // FIX: Added 100.dp bottom padding so items clear the FAB
                                contentPadding = PaddingValues(top = 16.dp, bottom = 100.dp)
                            ) {
                                items(categories) { category ->
                                    CategoryCard(
                                        category = category,
                                        onEdit = {
                                            categoryToEdit = it
                                            showAddSheet = true
                                        },
                                        onDelete = { categoryToDelete = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        val selectedTabType = tabs[pagerState.currentPage]
        AddCategoryBottomSheet(
            category = categoryToEdit,
            type = selectedTabType,
            onDismiss = {
                showAddSheet = false
                categoryToEdit = null
            },
            onSave = { name, color ->
                if (categoryToEdit == null) {
                    viewModel.addCategory(name, color, selectedTabType)
                } else {
                    viewModel.updateCategory(categoryToEdit!!, name, color)
                }
                showAddSheet = false
                categoryToEdit = null
            }
        )
    }

    categoryToDelete?.let { cat ->
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title = { Text("Delete '${cat.name}'?", fontWeight = FontWeight.Bold) },
            text = { Text("Transactions using this category will keep their current label. This action cannot be undone.") },
            containerColor = MaterialTheme.colorScheme.surface,
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteCategory(cat)
                    categoryToDelete = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }
}

@Composable
fun CategoryCard(
    category: Category,
    onEdit: (Category) -> Unit,
    onDelete: (Category) -> Unit
) {
    val catColor = try {
        Color(android.graphics.Color.parseColor(category.color))
    } catch (e: Exception) {
        Color(0xFFFF9800)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(catColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(catColor)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Text(
                text = category.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (category.isSystem) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Default",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { onEdit(category) },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDelete(category) },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.1f))
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyCategoryState(type: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "📁", fontSize = 40.sp)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No $type Categories",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Create custom categories to organize\nyour transactions perfectly.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

val presetColors = listOf(
    "#F44336", "#FF5722", "#FF9800", "#FFC107", "#4CAF50", "#009688",
    "#2196F3", "#3F51B5", "#9C27B0", "#E91E63", "#607D8B", "#795548"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCategoryBottomSheet(
    category: Category?,
    type: CategoryType,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(category?.name ?: "") }
    var selectedColor by remember { mutableStateOf(category?.color ?: presetColors.first()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = bottomSheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 40.dp, top = 8.dp)
        ) {
            Text(
                text = if (category == null) "Add ${type.name.lowercase().replaceFirstChar { it.uppercase() }} Category" else "Edit Category",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 30) name = it },
                label = { Text("Category Name") },
                supportingText = {
                    Text(
                        text = "${name.length} / 30",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFFFF9800),
                    focusedLabelColor = Color(0xFFFF9800)
                )
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text("Select Color", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(12.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(presetColors) { colorHex ->
                    val isSelected = selectedColor.equals(colorHex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) Color(android.graphics.Color.parseColor(colorHex)).copy(alpha = 0.2f)
                                else Color.Transparent
                            )
                            .clickable { selectedColor = colorHex },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(android.graphics.Color.parseColor(colorHex))),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isNotEmpty() && selectedColor.isNotEmpty()) {
                        onSave(trimmedName, selectedColor)
                    }
                },
                enabled = name.trim().isNotEmpty() && selectedColor.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF9800),
                    contentColor = Color.White,
                    disabledContainerColor = Color(0xFFFF9800).copy(alpha = 0.5f)
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = if(name.isNotEmpty()) 6.dp else 0.dp)
            ) {
                Text("Save Category", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ProUpsellScreen(onBack: () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val isWideScreen = maxWidth > 600.dp
        val maxContentWidth = if (isWideScreen) 600.dp else maxWidth

        Scaffold(
            topBar = {
                @OptIn(ExperimentalMaterial3Api::class)
                CenterAlignedTopAppBar(
                    title = { Text("Manage Categories", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .width(maxContentWidth)
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(28.dp)),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color(0xFFFF9800).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Pro Feature",
                                modifier = Modifier.size(40.dp),
                                tint = Color(0xFFFF9800)
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        Text(
                            "Pro Feature",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            "Upgrade to TrackEasy Pro to create and manage unlimited custom categories to fit your lifestyle perfectly.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            lineHeight = 22.sp
                        )

                        Spacer(modifier = Modifier.height(32.dp))

                        Button(
                            onClick = { /* Handle Pro Upgrade Intent */ },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFF9800),
                                contentColor = Color.White
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
                        ) {
                            Text("Upgrade to Pro", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}