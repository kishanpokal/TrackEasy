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

class PrivacyPolicyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("PrivacyPolicyActivity", "Could not hide navigation bar: ${e.message}")
        }
        enableEdgeToEdge()
        setContent {
            TrackEasyTheme {
                Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                ) { PrivacyPolicyScreen() }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("PrivacyPolicyActivity", "Could not restore navigation bar: ${e.message}")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyScreen() {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var expandedSections by remember { mutableStateOf(setOf<Int>()) }

    // Responsive design parameters
    val screenWidth = configuration.screenWidthDp.dp
    val isTablet = screenWidth >= 600.dp
    val isLargeScreen = screenWidth >= 840.dp
    val contentMaxWidth =
            when {
                isLargeScreen -> 900.dp
                isTablet -> 700.dp
                else -> screenWidth
            }
    val horizontalPadding =
            when {
                isLargeScreen -> 48.dp
                isTablet -> 32.dp
                else -> 20.dp
            }
    val titleSize =
            when {
                isLargeScreen -> 32.sp
                isTablet -> 28.sp
                else -> 24.sp
            }
    val bodySize =
            when {
                isLargeScreen -> 17.sp
                isTablet -> 16.sp
                else -> 15.sp
            }

    val effectiveDate = remember {
        LocalDate.of(2026, 1, 26).format(DateTimeFormatter.ofPattern("MMMM dd, yyyy"))
    }
    val privacyUrl = "https://trackeasycare.github.io/trackeasy-legal/"
    val supportEmail = "trackeasycare@gmail.com"

    Scaffold(
            topBar = {
                TopAppBar(
                        title = {
                            Text(
                                    "Privacy Policy",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = if (isTablet) 22.sp else 20.sp
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { (context as? ComponentActivity)?.finish() }) {
                                Icon(
                                        Icons.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        },
                        actions = {
                            FilledTonalIconButton(
                                    onClick = {
                                        val intent =
                                                Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))
                                        context.startActivity(intent)
                                    }
                            ) { Icon(Icons.Filled.OpenInNew, contentDescription = "Open online") }
                        },
                        colors =
                                TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                )
                )
            },
            modifier = Modifier.fillMaxSize()
    ) { paddingValues ->
        Box(
                modifier = Modifier.fillMaxSize().padding(paddingValues),
                contentAlignment = Alignment.TopCenter
        ) {
            Column(
                    modifier =
                            Modifier.widthIn(max = contentMaxWidth)
                                    .fillMaxWidth()
                                    .verticalScroll(scrollState)
                                    .padding(
                                            horizontal = horizontalPadding,
                                            vertical = if (isTablet) 24.dp else 16.dp
                                    )
            ) {
                // Hero Section
                Box(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(if (isTablet) 28.dp else 24.dp))
                                        .background(
                                                Brush.verticalGradient(
                                                        colors =
                                                                listOf(
                                                                        MaterialTheme.colorScheme
                                                                                .primaryContainer,
                                                                        MaterialTheme.colorScheme
                                                                                .secondaryContainer
                                                                )
                                                )
                                        )
                                        .padding(if (isTablet) 32.dp else 24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                                Icons.Filled.Lock,
                                contentDescription = null,
                                modifier =
                                        Modifier.size(if (isTablet) 72.dp else 56.dp)
                                                .clip(CircleShape)
                                                .background(
                                                        MaterialTheme.colorScheme.primary.copy(
                                                                alpha = 0.1f
                                                        )
                                                )
                                                .padding(if (isTablet) 16.dp else 12.dp),
                                tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(if (isTablet) 20.dp else 16.dp))
                        Text(
                                text = "Privacy Policy for TrackEasy",
                                fontSize = titleSize,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(if (isTablet) 12.dp else 8.dp))
                        Text(
                                text = "Last Updated: $effectiveDate",
                                fontSize = if (isTablet) 16.sp else 14.sp,
                                color =
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                alpha = 0.7f
                                        ),
                                textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(if (isTablet) 20.dp else 16.dp))
                        Text(
                                text =
                                        "TrackEasy respects your privacy. This Privacy Policy explains how user information is collected, used, stored, and protected when you use the TrackEasy mobile application.",
                                fontSize = bodySize,
                                lineHeight = if (isTablet) 26.sp else 22.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(modifier = Modifier.height(if (isTablet) 32.dp else 24.dp))

                // Quick Actions
                if (isTablet) {
                    Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        QuickActionCard(
                                icon = Icons.Filled.Email,
                                label = "Contact Support",
                                modifier = Modifier.weight(1f),
                                isTablet = isTablet,
                                onClick = {
                                    val mail = Intent(Intent.ACTION_SENDTO)
                                    mail.data = Uri.parse("mailto:$supportEmail")
                                    mail.putExtra(Intent.EXTRA_SUBJECT, "Privacy Policy Inquiry")
                                    context.startActivity(Intent.createChooser(mail, "Send email"))
                                }
                        )
                        QuickActionCard(
                                icon = Icons.Filled.Language,
                                label = "View Online",
                                modifier = Modifier.weight(1f),
                                isTablet = isTablet,
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))
                                    context.startActivity(intent)
                                }
                        )
                        QuickActionCard(
                                icon = Icons.Filled.Share,
                                label = "Share Policy",
                                modifier = Modifier.weight(1f),
                                isTablet = isTablet,
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND)
                                    shareIntent.type = "text/plain"
                                    shareIntent.putExtra(
                                            Intent.EXTRA_SUBJECT,
                                            "TrackEasy Privacy Policy"
                                    )
                                    shareIntent.putExtra(Intent.EXTRA_TEXT, privacyUrl)
                                    context.startActivity(
                                            Intent.createChooser(shareIntent, "Share via")
                                    )
                                }
                        )
                        QuickActionCard(
                                icon = Icons.Filled.Gavel,
                                label = "Terms & Conditions",
                                modifier = Modifier.weight(1f),
                                isTablet = isTablet,
                                onClick = {
                                    context.startActivity(
                                            Intent(context, TermsOfUseActivity::class.java)
                                    )
                                }
                        )
                    }
                } else {
                    Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickActionCard(
                                icon = Icons.Filled.Email,
                                label = "Contact Us",
                                modifier = Modifier.weight(1f),
                                isTablet = false,
                                onClick = {
                                    val mail = Intent(Intent.ACTION_SENDTO)
                                    mail.data = Uri.parse("mailto:$supportEmail")
                                    mail.putExtra(Intent.EXTRA_SUBJECT, "Privacy Policy Inquiry")
                                    context.startActivity(Intent.createChooser(mail, "Send email"))
                                }
                        )
                        QuickActionCard(
                                icon = Icons.Filled.Language,
                                label = "View Online",
                                modifier = Modifier.weight(1f),
                                isTablet = false,
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))
                                    context.startActivity(intent)
                                }
                        )
                        QuickActionCard(
                                icon = Icons.Filled.Gavel,
                                label = "View Terms",
                                modifier = Modifier.weight(1f),
                                isTablet = false,
                                onClick = {
                                    context.startActivity(
                                            Intent(context, TermsOfUseActivity::class.java)
                                    )
                                }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(if (isTablet) 32.dp else 24.dp))

                // Introduction Section
                InfoCard(
                        title = "1. Introduction",
                        icon = Icons.Filled.Info,
                        isTablet = isTablet,
                        bodySize = bodySize
                ) {
                    Text(
                            text =
                                    "TrackEasy (\"the app\", \"we\", \"our\") respects your privacy. This Privacy Policy explains how user information is collected, used, stored, and protected when you use the TrackEasy mobile application.",
                            fontSize = bodySize,
                            lineHeight = if (isTablet) 26.sp else 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Information We Collect
                ExpandableSection(
                        index = 1,
                        icon = Icons.Filled.CollectionsBookmark,
                        title = "2. Information We Collect",
                        expanded = expandedSections.contains(1),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(1)) {
                                        expandedSections - 1
                                    } else {
                                        expandedSections + 1
                                    }
                        }
                ) {
                    SectionSubtitle("2.1 Personal Information", bodySize)
                    BulletPoint("Email address (used for authentication)", bodySize)
                    BulletPoint("User profile information (if provided voluntarily)", bodySize)
                    Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))
                    SectionSubtitle("2.2 User-Entered Data", bodySize)
                    BulletPoint("Expenses and income entries", bodySize)
                    BulletPoint("Budget, goals, and category information", bodySize)
                    BulletPoint("Notes or descriptions entered by the user", bodySize)
                    Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))
                    SectionSubtitle("2.3 Technical & Usage Data", bodySize)
                    BulletPoint("Device type and Android version", bodySize)
                    BulletPoint("App usage patterns", bodySize)
                    BulletPoint("Crash and performance logs", bodySize)
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // How We Use Information
                ExpandableSection(
                        index = 2,
                        icon = Icons.Filled.Layers,
                        title = "3. How We Use Information",
                        expanded = expandedSections.contains(2),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(2)) {
                                        expandedSections - 2
                                    } else {
                                        expandedSections + 2
                                    }
                        }
                ) {
                    Text(
                            text = "We use collected information to:",
                            fontSize = bodySize,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BulletPoint("Provide core app functionality", bodySize)
                    BulletPoint("Securely sync data across devices", bodySize)
                    BulletPoint("Improve app performance and reliability", bodySize)
                    BulletPoint("Send reminders and notifications", bodySize)
                    BulletPoint("Prevent misuse and ensure app stability", bodySize)
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Data Storage & Security
                ExpandableSection(
                        index = 3,
                        icon = Icons.Filled.Security,
                        title = "4. Data Storage & Security",
                        expanded = expandedSections.contains(3),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(3)) {
                                        expandedSections - 3
                                    } else {
                                        expandedSections + 3
                                    }
                        }
                ) {
                    BulletPoint(
                            "User data is stored securely using Google Firebase services",
                            bodySize
                    )
                    BulletPoint(
                            "Data is protected using industry-standard security practices",
                            bodySize
                    )
                    BulletPoint(
                            "We do not store sensitive financial credentials (bank account, card, UPI)",
                            bodySize
                    )
                    Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))
                    ServiceChip("Firebase Authentication", isTablet, bodySize)
                    Spacer(modifier = Modifier.height(8.dp))
                    ServiceChip("Firebase Firestore", isTablet, bodySize)
                    Spacer(modifier = Modifier.height(8.dp))
                    ServiceChip("Firebase Analytics", isTablet, bodySize)
                    Spacer(modifier = Modifier.height(8.dp))
                    ServiceChip("Google Play Services", isTablet, bodySize)
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Data Sharing & Disclosure
                ExpandableSection(
                        index = 4,
                        icon = Icons.Filled.Share,
                        title = "5. Data Sharing & Disclosure",
                        expanded = expandedSections.contains(4),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(4)) {
                                        expandedSections - 4
                                    } else {
                                        expandedSections + 4
                                    }
                        }
                ) {
                    Text(
                            text = "We do not sell, rent, or trade user data.",
                            fontSize = bodySize,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            lineHeight = if (isTablet) 26.sp else 22.sp
                    )
                    Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))
                    Text(
                            text = "Data may be shared only with:",
                            fontSize = bodySize,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BulletPoint(
                            "Google Firebase (for authentication, storage, analytics)",
                            bodySize
                    )
                    BulletPoint("Google Play Services (for app functionality)", bodySize)
                    Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))
                    Text(
                            text =
                                    "All third-party services comply with their own privacy standards.",
                            fontSize = bodySize,
                            lineHeight = if (isTablet) 26.sp else 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Permissions Used
                ExpandableSection(
                        index = 5,
                        icon = Icons.Filled.VerifiedUser,
                        title = "6. Permissions Used",
                        expanded = expandedSections.contains(5),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(5)) {
                                        expandedSections - 5
                                    } else {
                                        expandedSections + 5
                                    }
                        }
                ) {
                    Text(
                            text = "TrackEasy may request:",
                            fontSize = bodySize,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BulletPoint("Internet access (cloud sync)", bodySize)
                    BulletPoint("Notification permission (reminders)", bodySize)
                    BulletPoint("Camera access (optional features, if enabled)", bodySize)
                    Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))
                    Text(
                            text = "Permissions are used only for intended features.",
                            fontSize = bodySize,
                            lineHeight = if (isTablet) 26.sp else 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Financial Disclaimer
                ExpandableSection(
                        index = 6,
                        icon = Icons.Filled.AccountBalance,
                        title = "7. Financial Disclaimer",
                        expanded = expandedSections.contains(6),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(6)) {
                                        expandedSections - 6
                                    } else {
                                        expandedSections + 6
                                    }
                        }
                ) {
                    Text(
                            text =
                                    "TrackEasy is a personal expense tracking tool only. It does not provide financial, investment, or professional advice.",
                            fontSize = bodySize,
                            lineHeight = if (isTablet) 26.sp else 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // User Control & Data Deletion
                ExpandableSection(
                        index = 7,
                        icon = Icons.Filled.Delete,
                        title = "8. User Control & Data Deletion",
                        expanded = expandedSections.contains(7),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(7)) {
                                        expandedSections - 7
                                    } else {
                                        expandedSections + 7
                                    }
                        }
                ) {
                    BulletPoint("Users can edit or delete their data within the app", bodySize)
                    BulletPoint(
                            "Account deletion removes associated data from our servers",
                            bodySize
                    )
                    BulletPoint(
                            "You may request data removal by contacting us at $supportEmail",
                            bodySize
                    )
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Children's Privacy
                ExpandableSection(
                        index = 8,
                        icon = Icons.Filled.ChildCare,
                        title = "9. Children's Privacy",
                        expanded = expandedSections.contains(8),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(8)) {
                                        expandedSections - 8
                                    } else {
                                        expandedSections + 8
                                    }
                        }
                ) {
                    Text(
                            text =
                                    "TrackEasy is not intended for children under the age of 13. We do not knowingly collect data from children.",
                            fontSize = bodySize,
                            lineHeight = if (isTablet) 26.sp else 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))

                // Changes to Policy
                ExpandableSection(
                        index = 9,
                        icon = Icons.Filled.Update,
                        title = "10. Changes to This Policy",
                        expanded = expandedSections.contains(9),
                        isTablet = isTablet,
                        bodySize = bodySize,
                        onToggle = {
                            expandedSections =
                                    if (expandedSections.contains(9)) {
                                        expandedSections - 9
                                    } else {
                                        expandedSections + 9
                                    }
                        }
                ) {
                    Text(
                            text =
                                    "This Privacy Policy may be updated periodically. Updates will be reflected on this page with a revised date.",
                            fontSize = bodySize,
                            lineHeight = if (isTablet) 26.sp else 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(if (isTablet) 32.dp else 24.dp))

                // Contact Section
                Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(if (isTablet) 24.dp else 20.dp),
                        colors =
                                CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                                ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                            modifier = Modifier.padding(if (isTablet) 28.dp else 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                                Icons.Filled.Support,
                                contentDescription = null,
                                modifier = Modifier.size(if (isTablet) 52.dp else 40.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))
                        Text(
                                text = "11. Contact Information",
                                fontSize = if (isTablet) 22.sp else 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(if (isTablet) 12.dp else 8.dp))
                        Text(
                                text =
                                        "If you have questions about this Privacy Policy, contact us at:",
                                fontSize = bodySize,
                                color =
                                        MaterialTheme.colorScheme.onTertiaryContainer.copy(
                                                alpha = 0.8f
                                        ),
                                textAlign = TextAlign.Center,
                                lineHeight = if (isTablet) 26.sp else 22.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                                text = supportEmail,
                                fontSize = if (isTablet) 17.sp else 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(if (isTablet) 16.dp else 12.dp))
                        Divider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color =
                                        MaterialTheme.colorScheme.onTertiaryContainer.copy(
                                                alpha = 0.2f
                                        )
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                                text = "Governed by the laws of India",
                                fontSize = if (isTablet) 15.sp else 13.sp,
                                color =
                                        MaterialTheme.colorScheme.onTertiaryContainer.copy(
                                                alpha = 0.6f
                                        ),
                                textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(modifier = Modifier.height(if (isTablet) 48.dp else 40.dp))
            }
        }
    }
}

@Composable
private fun QuickActionCard(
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
            elevation =
                    CardDefaults.elevatedCardElevation(
                            defaultElevation = if (isTablet) 3.dp else 2.dp
                    )
    ) {
        Column(
                modifier = Modifier.fillMaxWidth().padding(if (isTablet) 20.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(if (isTablet) 40.dp else 32.dp),
                    tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(if (isTablet) 12.dp else 8.dp))
            Text(
                    text = label,
                    fontSize = if (isTablet) 16.sp else 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun InfoCard(
        title: String,
        icon: ImageVector,
        isTablet: Boolean,
        bodySize: androidx.compose.ui.unit.TextUnit,
        content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(if (isTablet) 20.dp else 16.dp),
            elevation =
                    CardDefaults.elevatedCardElevation(
                            defaultElevation = if (isTablet) 3.dp else 2.dp
                    )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(if (isTablet) 24.dp else 20.dp)) {
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                        icon,
                        contentDescription = null,
                        modifier =
                                Modifier.size(if (isTablet) 28.dp else 24.dp)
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
private fun ExpandableSection(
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
            elevation =
                    CardDefaults.elevatedCardElevation(
                            defaultElevation =
                                    if (expanded) {
                                        if (isTablet) 5.dp else 4.dp
                                    } else {
                                        if (isTablet) 3.dp else 2.dp
                                    }
                    )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(if (isTablet) 24.dp else 20.dp)) {
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                        icon,
                        contentDescription = null,
                        modifier =
                                Modifier.size(if (isTablet) 28.dp else 24.dp)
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
                    enter =
                            expandVertically(
                                    animationSpec = tween(300, easing = FastOutSlowInEasing)
                            ) + fadeIn(animationSpec = tween(300)),
                    exit =
                            shrinkVertically(
                                    animationSpec = tween(300, easing = FastOutSlowInEasing)
                            ) + fadeOut(animationSpec = tween(300))
            ) {
                Column(modifier = Modifier.padding(top = if (isTablet) 20.dp else 16.dp)) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun BulletPoint(text: String, bodySize: androidx.compose.ui.unit.TextUnit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Box(
                modifier =
                        Modifier.size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .align(Alignment.Top)
                                .offset(y = 9.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
                text = text,
                fontSize = bodySize,
                lineHeight = (bodySize.value * 1.5).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ServiceChip(
        service: String,
        isTablet: Boolean,
        bodySize: androidx.compose.ui.unit.TextUnit
) {
    Surface(
            shape = RoundedCornerShape(if (isTablet) 12.dp else 8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth()
    ) {
        Row(
                modifier =
                        Modifier.padding(
                                horizontal = if (isTablet) 16.dp else 12.dp,
                                vertical = if (isTablet) 12.dp else 8.dp
                        ),
                verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(if (isTablet) 20.dp else 16.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(modifier = Modifier.width(if (isTablet) 12.dp else 8.dp))
            Text(
                    text = service,
                    fontSize = if (isTablet) (bodySize.value + 1).sp else bodySize,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun SectionSubtitle(text: String, bodySize: androidx.compose.ui.unit.TextUnit) {
    Text(
            text = text,
            fontSize = (bodySize.value + 1).sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 8.dp)
    )
}
