package com.kishan.trackeasy.legal

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class TermsOfUseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("TermsOfUseActivity", "Could not hide navigation bar: ${e.message}")
        }
        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.LIGHT) }
            val db = FirebaseFirestore.getInstance()
            val uid = FirebaseAuth.getInstance().currentUser?.uid

            LaunchedEffect(uid) {
                if (uid != null) {
                    try {
                        val doc = db.collection("users").document(uid).get().await()
                        val t = doc.getString("theme") ?: "light"
                        themeMode = when (t ) { "dark" -> ThemeMode.DARK; "amoled" -> ThemeMode.AMOLED; else -> ThemeMode.LIGHT }
                    } catch (e: Exception) {
                        Log.e("TermsOfUse", "Failed to get theme", e)
                    }
                }
            }

            TrackEasyTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TermsOfUseScreen()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermsOfUseScreen() {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var expandedSections by remember { mutableStateOf(setOf<Int>()) }

    val screenWidth = configuration.screenWidthDp.dp
    val isTablet = screenWidth >= 600.dp
    val isLargeScreen = screenWidth >= 840.dp
    val contentMaxWidth = when {
        isLargeScreen -> 900.dp
        isTablet -> 700.dp
        else -> screenWidth
    }
    val horizontalPadding = when {
        isLargeScreen -> 48.dp
        isTablet -> 32.dp
        else -> 20.dp
    }
    val bodySize = when {
        isLargeScreen -> 17.sp
        isTablet -> 16.sp
        else -> 15.sp
    }

    val privacyUrl = "https://trackeasycare.github.io/trackeasy-legal/terms"
    val supportEmail = "trackeasycare@gmail.com"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Terms of Service", fontWeight = FontWeight.SemiBold, fontSize = if (isTablet) 22.sp else 20.sp) },
                navigationIcon = {
                    IconButton(onClick = { (context as? ComponentActivity)?.finish() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    FilledTonalIconButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))) }) { 
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open online") 
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxWidth().verticalScroll(scrollState).padding(horizontal = horizontalPadding, vertical = if (isTablet) 24.dp else 16.dp)
            ) {
                // Hero Section
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(if (isTablet) 28.dp else 24.dp))
                        .background(Brush.verticalGradient(colors = listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer)))
                        .padding(if (isTablet) 32.dp else 24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Gavel, contentDescription = null, modifier = Modifier.size(if (isTablet) 72.dp else 56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)).padding(if (isTablet) 16.dp else 12.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Terms of Service", fontSize = if (isTablet) 32.sp else 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Last Updated: March 20, 2026", fontSize = if (isTablet) 16.sp else 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))

                // Intro Text
                Text("This Terms of Service document applies to the TrackEasy mobile application.", fontSize = bodySize, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(24.dp))

                // 1. Acceptance of Terms
                TermsExpandableSection(index = 1, icon = Icons.Filled.CheckCircle, title = "1. Acceptance of Terms", expanded = expandedSections.contains(1), isTablet = isTablet, bodySize = bodySize, onToggle = { expandedSections = if (expandedSections.contains(1)) expandedSections - 1 else expandedSections + 1 }) {
                    Text("By downloading or using TrackEasy, these terms will automatically apply to you – you should make sure therefore that you read them carefully before using the app.", fontSize = bodySize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(12.dp))

                // 2. App Usage
                TermsExpandableSection(index = 2, icon = Icons.Filled.PhoneAndroid, title = "2. App Usage", expanded = expandedSections.contains(2), isTablet = isTablet, bodySize = bodySize, onToggle = { expandedSections = if (expandedSections.contains(2)) expandedSections - 2 else expandedSections + 2 }) {
                    Text("TrackEasy provides a platform for scanning bills and logging personal expenses. You understand that the OCR (Optical Character Recognition) processing might occasionally produce inaccurate results. You are responsible for manually verifying the amounts, vendors, and dates logged by the app. We do not accept liability for any financial miscalculations resulting from app usage.", fontSize = bodySize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(12.dp))

                // 3. Subscriptions and Ad Rewards
                TermsExpandableSection(index = 3, icon = Icons.Filled.WorkspacePremium, title = "3. Subscriptions and Ad Rewards", expanded = expandedSections.contains(3), isTablet = isTablet, bodySize = bodySize, onToggle = { expandedSections = if (expandedSections.contains(3)) expandedSections - 3 else expandedSections + 3 }) {
                    Text("TrackEasy provides free features subsidized by Google AdMob, and premium features via a \"Pro\" subscription or earned ad credits. We reserve the right to change the ad frequency, reward amounts, and subscription pricing at any time. Any attempts to manipulate, hack, or spoof the AdMob Server-Side Verification system to artificially inflate your scan credits will result in immediate termination of your account.", fontSize = bodySize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(12.dp))

                // 4. Intellectual Property
                TermsExpandableSection(index = 4, icon = Icons.Filled.Copyright, title = "4. Intellectual Property", expanded = expandedSections.contains(4), isTablet = isTablet, bodySize = bodySize, onToggle = { expandedSections = if (expandedSections.contains(4)) expandedSections - 4 else expandedSections + 4 }) {
                    Text("The app itself, and all the trademarks, copyright, database rights, and other intellectual property rights related to it, still belong to the TrackEasy Team. You are not allowed to copy or modify the app, any part of the app, or our trademarks in any way.", fontSize = bodySize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(12.dp))

                // 5. Termination
                TermsExpandableSection(index = 5, icon = Icons.Filled.Block, title = "5. Termination", expanded = expandedSections.contains(5), isTablet = isTablet, bodySize = bodySize, onToggle = { expandedSections = if (expandedSections.contains(5)) expandedSections - 5 else expandedSections + 5 }) {
                    Text("We may terminate or suspend your access to the Service immediately, without prior notice or liability, under our sole discretion, for any reason whatsoever, including without limitation if you breach the Terms of Service.", fontSize = bodySize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(32.dp))

                // Contact Section
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.Support, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.height(12.dp))
                        Text(text = "Contact Information", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.height(8.dp))
                        Text(text = "If you have questions about these Terms of Service, contact us at:", fontSize = bodySize, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(text = supportEmail, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermsExpandableSection(
    index: Int,
    icon: ImageVector,
    title: String,
    expanded: Boolean,
    isTablet: Boolean,
    bodySize: androidx.compose.ui.unit.TextUnit,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isTablet) 20.dp else 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
        onClick = onToggle
    ) {
        Column(modifier = Modifier.padding(if (isTablet) 24.dp else 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(if (isTablet) 44.dp else 36.dp)
                        .clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(if (isTablet) 24.dp else 20.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = title,
                    fontSize = if (isTablet) 20.sp else 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(16.dp))
                    content()
                }
            }
        }
    }
}

@Composable
fun TermsBulletPoint(text: String, bodySize: androidx.compose.ui.unit.TextUnit) {
    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.Top) {
        Box(modifier = Modifier.padding(top = 8.dp, end = 12.dp).size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Text(text = text, fontSize = bodySize, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}