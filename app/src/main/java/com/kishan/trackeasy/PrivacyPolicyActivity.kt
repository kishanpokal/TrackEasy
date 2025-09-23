package com.kishan.trackeasy

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class PrivacyPolicyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Let Compose handle window insets
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Try to hide the system navigation bar while this Activity is visible.
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Exception) {
            Log.w("PrivacyPolicyActivity", "Could not hide navigation bar: ${e.message}")
        }

        // Hide system bars (navigation bar and status bar)
        enableEdgeToEdge()

        setContent {
            TrackEasyTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    PrivacyPolicyScreen()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Restore the system navigation bar when leaving this Activity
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
    var expandedSections by remember { mutableStateOf(setOf<Int>()) }

    val effectiveDate = remember {
        LocalDate.of(2025, 12, 5)
            .format(DateTimeFormatter.ofPattern("MMMM dd, yyyy"))
    }

    val privacyUrl = "#"
    val supportEmail = "trackeasycare@gmail.com"

    // Scroll-based fade effect
    val scrollProgress = (scrollState.value / 500f).coerceIn(0f, 1f)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Privacy Policy",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        (context as? ComponentActivity)?.finish()
                    }) {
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
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))
                            context.startActivity(intent)
                        }
                    ) {
                        Icon(
                            Icons.Filled.OpenInNew,
                            contentDescription = "Open online"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Hero Section with Gradient
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.secondaryContainer
                            )
                        )
                    )
                    .padding(24.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                            .padding(12.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Your Privacy Matters",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Effective Date: $effectiveDate",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "TrackEasy is committed to protecting your privacy. This policy explains how we handle your data.",
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickActionCard(
                    icon = Icons.Filled.Email,
                    label = "Contact Us",
                    modifier = Modifier.weight(1f),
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
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))
                        context.startActivity(intent)
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Policy Sections
            ExpandableSection(
                index = 1,
                icon = Icons.Filled.CollectionsBookmark,
                title = "Information We Collect",
                expanded = expandedSections.contains(1),
                onToggle = {
                    expandedSections = if (expandedSections.contains(1)) {
                        expandedSections - 1
                    } else {
                        expandedSections + 1
                    }
                }
            ) {
                Text(
                    text = "We collect personal information you provide (e.g., email when registering), and automatically collected information (device info, crash reports, analytics).",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Third-party Services:",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                ServiceChip("Firebase Analytics")
                Spacer(modifier = Modifier.height(6.dp))
                ServiceChip("Firebase Crashlytics")
                Spacer(modifier = Modifier.height(6.dp))
                ServiceChip("Google Play Services")
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 2,
                icon = Icons.Filled.Layers,
                title = "How We Use Your Information",
                expanded = expandedSections.contains(2),
                onToggle = {
                    expandedSections = if (expandedSections.contains(2)) {
                        expandedSections - 2
                    } else {
                        expandedSections + 2
                    }
                }
            ) {
                BulletPoint("Provide and improve app features and performance")
                BulletPoint("Respond to support requests and communicate updates")
                BulletPoint("Analytics and crash reporting (opt-out available)")
                BulletPoint("Ensure security and prevent fraud")
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 3,
                icon = Icons.Filled.Storage,
                title = "Data Retention & Deletion",
                expanded = expandedSections.contains(3),
                onToggle = {
                    expandedSections = if (expandedSections.contains(3)) {
                        expandedSections - 3
                    } else {
                        expandedSections + 3
                    }
                }
            ) {
                Text(
                    text = "We retain personal data only as long as necessary for the purposes described. You may request deletion by contacting us at $supportEmail. Backups may persist for a limited period after deletion.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 4,
                icon = Icons.Filled.LocationOn,
                title = "California / CCPA Rights",
                expanded = expandedSections.contains(4),
                onToggle = {
                    expandedSections = if (expandedSections.contains(4)) {
                        expandedSections - 4
                    } else {
                        expandedSections + 4
                    }
                }
            ) {
                Text(
                    text = "If you are a California resident, you may request access, deletion, or opt-out of sale of your personal information by contacting us at $supportEmail.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 5,
                icon = Icons.Filled.Public,
                title = "EU / GDPR Rights",
                expanded = expandedSections.contains(5),
                onToggle = {
                    expandedSections = if (expandedSections.contains(5)) {
                        expandedSections - 5
                    } else {
                        expandedSections + 5
                    }
                }
            ) {
                Text(
                    text = "If you are in the EU, you have rights to access, rectify, erase, restrict processing, and data portability. To exercise these, contact $supportEmail.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 6,
                icon = Icons.Filled.Security,
                title = "Security Measures",
                expanded = expandedSections.contains(6),
                onToggle = {
                    expandedSections = if (expandedSections.contains(6)) {
                        expandedSections - 6
                    } else {
                        expandedSections + 6
                    }
                }
            ) {
                Text(
                    text = "We use industry standard measures to protect data in transit and at rest (e.g., HTTPS, encryption). No system is perfect, but we take reasonable precautions to safeguard your information.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 7,
                icon = Icons.Filled.ChildCare,
                title = "Children's Privacy",
                expanded = expandedSections.contains(7),
                onToggle = {
                    expandedSections = if (expandedSections.contains(7)) {
                        expandedSections - 7
                    } else {
                        expandedSections + 7
                    }
                }
            ) {
                Text(
                    text = "Our App is not directed to children under 13. We do not knowingly collect personal data from children under 13. If you believe we have, contact us and we will remove it promptly.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Contact Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Support,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Questions or Concerns?",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Contact us at $supportEmail",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Governed by the laws of the United States",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun QuickActionCard(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ExpandableSection(
    index: Int,
    icon: ImageVector,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = if (expanded) 4.dp else 2.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(4.dp),
                    tint = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(top = 16.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun BulletPoint(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .align(Alignment.Top)
                .offset(y = 8.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = text,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ServiceChip(service: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = service,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}