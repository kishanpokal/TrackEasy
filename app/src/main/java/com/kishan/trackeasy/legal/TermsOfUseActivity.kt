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
            TrackEasyTheme {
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
        } catch (e: Exception) {
            Log.w("TermsOfUseActivity", "Could not restore navigation bar: ${e.message}")
        }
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
    val titleSize = when {
        isLargeScreen -> 32.sp
        isTablet -> 28.sp
        else -> 24.sp
    }
    val bodySize = when {
        isLargeScreen -> 17.sp
        isTablet -> 16.sp
        else -> 15.sp
    }

    val effectiveDate = remember { LocalDate.of(2026, 1, 26).format(DateTimeFormatter.ofPattern("MMMM dd, yyyy")) }
    val termsUrl = "https://trackeasycare.github.io/trackeasy-legal/terms"
    val supportEmail = "trackeasycare@gmail.com"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "Terms & Conditions", fontWeight = FontWeight.SemiBold, fontSize = if (isTablet) 22.sp else 20.sp) },
                navigationIcon = {
                    IconButton(onClick = { (context as? ComponentActivity)?.finish() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    FilledTonalIconButton(onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(termsUrl))
                        context.startActivity(intent)
                    }) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open online")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = horizontalPadding, vertical = if (isTablet) 24.dp else 16.dp)
            ) {
                // Hero Section
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (isTablet) 28.dp else 24.dp))
                        .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer)))
                        .padding(if (isTablet) 32.dp else 24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Gavel, contentDescription = null, modifier = Modifier.size(if (isTablet) 72.dp else 56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)).padding(if (isTablet) 16.dp else 12.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(if (isTablet) 20.dp else 16.dp))
                        Text(text = "Terms & Conditions for TrackEasy", fontSize = titleSize, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(if (isTablet) 12.dp else 8.dp))
                        Text(text = "Last Updated: $effectiveDate", fontSize = if (isTablet) 16.sp else 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(if (isTablet) 20.dp else 16.dp))
                        Text(text = "By downloading, installing, or using TrackEasy, you agree to be bound by these Terms & Conditions. If you do not agree, you must stop using the app.", fontSize = bodySize, lineHeight = if (isTablet) 26.sp else 22.sp, color = MaterialTheme.colorScheme.onPrimaryContainer, textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(if (isTablet) 32.dp else 24.dp))

                // Quick Actions
                if (isTablet) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                        TermsQuickActionCard(Icons.Filled.Email, "Contact Support", Modifier.weight(1f), isTablet) {
                            val mail = Intent(Intent.ACTION_SENDTO)
                            mail.data = Uri.parse("mailto:$supportEmail")
                            mail.putExtra(Intent.EXTRA_SUBJECT, "Terms & Conditions Inquiry")
                            context.startActivity(Intent.createChooser(mail, "Send email"))
                        }
                        TermsQuickActionCard(Icons.Filled.Language, "View Online", Modifier.weight(1f), isTablet) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(termsUrl)))
                        }
                        TermsQuickActionCard(Icons.Filled.Share, "Share Terms", Modifier.weight(1f), isTablet) {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "TrackEasy Terms & Conditions")
                                putExtra(Intent.EXTRA_TEXT, termsUrl)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share via"))
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                        TermsQuickActionCard(Icons.Filled.Email, "Contact Us", Modifier.weight(1f), isTablet) {
                            val mail = Intent(Intent.ACTION_SENDTO)
                            mail.data = Uri.parse("mailto:$supportEmail")
                            mail.putExtra(Intent.EXTRA_SUBJECT, "Terms & Conditions Inquiry")
                            context.startActivity(Intent.createChooser(mail, "Send email"))
                        }
                        TermsQuickActionCard(Icons.Filled.Language, "View Online", Modifier.weight(1f), isTablet) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(termsUrl)))
                        }
                    }
                }
                Spacer(Modifier.height(if (isTablet) 32.dp else 24.dp))

                // Acceptance of Terms - Non-expandable
                TermsInfoCard(
                    title = "1. Acceptance of Terms",
                    icon = Icons.Filled.CheckCircle,
                    isTablet = isTablet,
                    bodySize = bodySize
                ) {
                    Text(
                        text = "By downloading, installing, or using TrackEasy (\"the app\"), you agree to be bound by these Terms & Conditions. If you do not agree, you must stop using the app.",
                        fontSize = bodySize,
                        lineHeight = if (isTablet) 26.sp else 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Description of Service
                TermsExpandableSection(
                    index = 2,
                    icon = Icons.Filled.Description,
                    title = "2. Description of Service",
                    expanded = expandedSections.contains(2),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(2)) {
                            expandedSections - 2
                        } else {
                            expandedSections + 2
                        }
                    }
                ) {
                    Text(
                        text = "TrackEasy is a personal expense and finance tracking application that allows users to record income, expenses, budgets, and goals for personal use only.",
                        fontSize = bodySize,
                        lineHeight = if (isTablet) 26.sp else 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Eligibility
                TermsExpandableSection(
                    index = 3,
                    icon = Icons.Filled.PersonOutline,
                    title = "3. Eligibility",
                    expanded = expandedSections.contains(3),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(3)) {
                            expandedSections - 3
                        } else {
                            expandedSections + 3
                        }
                    }
                ) {
                    TermsBulletPoint("You must be at least 13 years old to use this app.", bodySize)
                    TermsBulletPoint("By using the app, you confirm that you meet this requirement.", bodySize)
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // User Responsibilities
                TermsExpandableSection(
                    index = 4,
                    icon = Icons.Filled.Assignment,
                    title = "4. User Responsibilities",
                    expanded = expandedSections.contains(4),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(4)) {
                            expandedSections - 4
                        } else {
                            expandedSections + 4
                        }
                    }
                ) {
                    Text(
                        text = "You agree to:",
                        fontSize = bodySize,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    TermsBulletPoint("Provide accurate information", bodySize)
                    TermsBulletPoint("Use the app only for lawful purposes", bodySize)
                    TermsBulletPoint("Keep your login credentials secure", bodySize)
                    TermsBulletPoint("Be responsible for all activity under your account", bodySize)
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Data Accuracy Disclaimer
                TermsExpandableSection(
                    index = 5,
                    icon = Icons.Filled.Warning,
                    title = "5. Data Accuracy Disclaimer",
                    expanded = expandedSections.contains(5),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(5)) {
                            expandedSections - 5
                        } else {
                            expandedSections + 5
                        }
                    }
                ) {
                    Text(
                        text = "All data entered into the app is provided by the user. TrackEasy does not verify the accuracy of user-entered information and is not responsible for incorrect data or results.",
                        fontSize = bodySize,
                        lineHeight = if (isTablet) 26.sp else 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Financial Disclaimer
                TermsExpandableSection(
                    index = 6,
                    icon = Icons.Filled.AttachMoney,
                    title = "6. Financial Disclaimer",
                    expanded = expandedSections.contains(6),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(6)) {
                            expandedSections - 6
                        } else {
                            expandedSections + 6
                        }
                    }
                ) {
                    Text(
                        text = "TrackEasy does not provide financial, investment, tax, or professional advice. All insights are for informational and personal tracking purposes only.",
                        fontSize = bodySize,
                        lineHeight = if (isTablet) 26.sp else 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Intellectual Property
                TermsExpandableSection(
                    index = 7,
                    icon = Icons.Filled.Copyright,
                    title = "7. Intellectual Property",
                    expanded = expandedSections.contains(7),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(7)) {
                            expandedSections - 7
                        } else {
                            expandedSections + 7
                        }
                    }
                ) {
                    TermsBulletPoint("All content, design, source code, logos, and features belong to TrackEasy.", bodySize)
                    TermsBulletPoint("You may not copy, modify, distribute, or reverse engineer the app without permission.", bodySize)
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Service Availability
                TermsExpandableSection(
                    index = 8,
                    icon = Icons.Filled.CloudQueue,
                    title = "8. Service Availability",
                    expanded = expandedSections.contains(8),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(8)) {
                            expandedSections - 8
                        } else {
                            expandedSections + 8
                        }
                    }
                ) {
                    TermsBulletPoint("We aim to keep the app available but do not guarantee uninterrupted access.", bodySize)
                    TermsBulletPoint("Features may be updated, modified, or discontinued without prior notice.", bodySize)
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Limitation of Liability
                TermsExpandableSection(
                    index = 9,
                    icon = Icons.Filled.Shield,
                    title = "9. Limitation of Liability",
                    expanded = expandedSections.contains(9),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(9)) {
                            expandedSections - 9
                        } else {
                            expandedSections + 9
                        }
                    }
                ) {
                    Text(
                        text = "TrackEasy shall not be liable for:",
                        fontSize = bodySize,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    TermsBulletPoint("Data loss due to device failure or user actions", bodySize)
                    TermsBulletPoint("Financial or personal decisions made using the app", bodySize)
                    TermsBulletPoint("Indirect or consequential damages", bodySize)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Use of the app is at your own risk.",
                        fontSize = bodySize,
                        lineHeight = if (isTablet) 26.sp else 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Account Suspension or Termination
                TermsExpandableSection(
                    index = 10,
                    icon = Icons.Filled.Block,
                    title = "10. Account Suspension or Termination",
                    expanded = expandedSections.contains(10),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(10)) {
                            expandedSections - 10
                        } else {
                            expandedSections + 10
                        }
                    }
                ) {
                    Text(
                        text = "We reserve the right to suspend or terminate accounts if:",
                        fontSize = bodySize,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    TermsBulletPoint("These terms are violated", bodySize)
                    TermsBulletPoint("The app is misused or abused", bodySize)
                    TermsBulletPoint("Required by law or policy enforcement", bodySize)
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Third-Party Services
                TermsExpandableSection(
                    index = 11,
                    icon = Icons.Filled.Handshake,
                    title = "11. Third-Party Services",
                    expanded = expandedSections.contains(11),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(11)) {
                            expandedSections - 11
                        } else {
                            expandedSections + 11
                        }
                    }
                ) {
                    Text(
                        text = "The app uses third-party services such as Google Firebase and Google Play Services. Their usage is governed by their respective terms and policies.",
                        fontSize = bodySize,
                        lineHeight = if (isTablet) 26.sp else 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Changes to Terms
                TermsExpandableSection(
                    index = 12,
                    icon = Icons.Filled.Update,
                    title = "12. Changes to Terms",
                    expanded = expandedSections.contains(12),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(12)) {
                            expandedSections - 12
                        } else {
                            expandedSections + 12
                        }
                    }
                ) {
                    Text(
                        text = "We may update these Terms & Conditions at any time. Continued use of the app constitutes acceptance of the updated terms.",
                        fontSize = bodySize,
                        lineHeight = if (isTablet) 26.sp else 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Governing Law
                TermsExpandableSection(
                    index = 13,
                    icon = Icons.Filled.Gavel,
                    title = "13. Governing Law",
                    expanded = expandedSections.contains(13),
                    isTablet = isTablet,
                    bodySize = bodySize,
                    onToggle = {
                        expandedSections = if (expandedSections.contains(13)) {
                            expandedSections - 13
                        } else {
                            expandedSections + 13
                        }
                    }
                ) {
                    Text(
                        text = "These Terms & Conditions are governed by the laws of India.",
                        fontSize = bodySize,
                        lineHeight = if (isTablet) 26.sp else 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(if (isTablet) 32.dp else 24.dp))

                // Contact Section
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(if (isTablet) 24.dp else 20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(if (isTablet) 28.dp else 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.Support, contentDescription = null, modifier = Modifier.size(if (isTablet) 52.dp else 40.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))
                        Text(text = "14. Contact Information", fontSize = if (isTablet) 22.sp else 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.height(if (isTablet) 12.dp else 8.dp))
                        Text(text = "If you have questions about these Terms & Conditions, contact us at:", fontSize = bodySize, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f), textAlign = TextAlign.Center, lineHeight = if (isTablet) 26.sp else 22.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(text = supportEmail, fontSize = if (isTablet) 17.sp else 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(if (isTablet) 16.dp else 12.dp))
                        Divider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.2f))
                        Spacer(Modifier.height(8.dp))
                        Text(text = "Governed by the laws of India", fontSize = if (isTablet) 15.sp else 13.sp, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.6f), textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(if (isTablet) 48.dp else 40.dp))
            }
        }
    }
}

@Composable
private fun TermsQuickActionCard(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    isTablet: Boolean,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(if (isTablet) 20.dp else 16.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isTablet) 3.dp else 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (isTablet) 20.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(if (isTablet) 40.dp else 32.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(if (isTablet) 12.dp else 8.dp))
            Text(text = label, fontSize = if (isTablet) 16.sp else 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun TermsInfoCard(
    title: String,
    icon: ImageVector,
    isTablet: Boolean,
    bodySize: androidx.compose.ui.unit.TextUnit,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isTablet) 20.dp else 16.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isTablet) 3.dp else 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isTablet) 24.dp else 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(if (isTablet) 28.dp else 24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(if (isTablet) 6.dp else 4.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(if (isTablet) 16.dp else 12.dp))
                Text(
                    text = title,
                    fontSize = if (isTablet) 19.sp else 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(if (isTablet) 20.dp else 16.dp))
            content()
        }
    }
}

@Composable
private fun TermsExpandableSection(
    index: Int,
    icon: ImageVector,
    title: String,
    expanded: Boolean,
    isTablet: Boolean,
    bodySize: androidx.compose.ui.unit.TextUnit,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isTablet) 20.dp else 16.dp),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = if (expanded) { if (isTablet) 5.dp else 4.dp } else { if (isTablet) 3.dp else 2.dp }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isTablet) 24.dp else 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(if (isTablet) 28.dp else 24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(if (isTablet) 6.dp else 4.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(if (isTablet) 16.dp else 12.dp))
                Text(
                    text = title,
                    fontSize = if (isTablet) 19.sp else 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    modifier = Modifier.size(if (isTablet) 28.dp else 24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(300, easing = FastOutSlowInEasing)) + fadeIn(tween(300)),
                exit = shrinkVertically(tween(300, easing = FastOutSlowInEasing)) + fadeOut(tween(300))
            ) {
                Column(Modifier.padding(top = if (isTablet) 20.dp else 16.dp)) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun TermsBulletPoint(text: String, bodySize: androidx.compose.ui.unit.TextUnit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).align(Alignment.Top).offset(y = 9.dp))
        Spacer(Modifier.width(14.dp))
        Text(text = text, fontSize = bodySize, lineHeight = (bodySize.value * 1.5).sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    }
}