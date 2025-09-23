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

        // Let Compose handle window insets
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Try to hide the system navigation bar while this Activity is visible.
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
        // Restore the system navigation bar when leaving this Activity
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
    var expandedSections by remember { mutableStateOf(setOf<Int>()) }

    val effectiveDate = remember {
        LocalDate.of(2025, 12, 5)
            .format(DateTimeFormatter.ofPattern("MMMM dd, yyyy"))
    }

    val termsUrl = "#"
    val supportEmail = "trackeasycare@gmail.com"

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Terms of Use",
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
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(termsUrl))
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
                        Icons.Filled.Description,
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
                        text = "Terms of Use",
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
                        text = "Welcome to TrackEasy. These Terms govern your access to and use of the TrackEasy mobile application. By using the App, you agree to these Terms.",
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
                        val subject = Uri.encode("TrackEasy - Terms of Use Inquiry")
                        val body = Uri.encode("Hello TrackEasy team,\n\nI have a question about the Terms of Use:\n\n")
                        val mailUri = Uri.parse("mailto:$supportEmail?subject=$subject&body=$body")
                        val intent = Intent(Intent.ACTION_SENDTO, mailUri)
                        context.startActivity(intent)
                    }
                )

                QuickActionCard(
                    icon = Icons.Filled.Language,
                    label = "View Online",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(termsUrl))
                        context.startActivity(intent)
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Terms Sections
            ExpandableSection(
                index = 1,
                icon = Icons.Filled.Gavel,
                title = "Acceptance of Terms",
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
                    text = "By using the App you agree to these Terms and our Privacy Policy. If you use the App on behalf of an organization, you represent that you have the authority to bind that organization to these Terms.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 2,
                icon = Icons.Filled.Update,
                title = "Changes to These Terms",
                expanded = expandedSections.contains(2),
                onToggle = {
                    expandedSections = if (expandedSections.contains(2)) {
                        expandedSections - 2
                    } else {
                        expandedSections + 2
                    }
                }
            ) {
                Text(
                    text = "We may modify these Terms from time to time. If we make material changes, we will update the Effective Date and provide notice within the App or by other means. Continued use after changes means you accept the updated Terms.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 3,
                icon = Icons.Filled.PhoneAndroid,
                title = "Using the App",
                expanded = expandedSections.contains(3),
                onToggle = {
                    expandedSections = if (expandedSections.contains(3)) {
                        expandedSections - 3
                    } else {
                        expandedSections + 3
                    }
                }
            ) {
                BulletPoint("You must follow all applicable laws and these Terms when using the App.")
                BulletPoint("You are responsible for maintaining the confidentiality of your account credentials and for all activity under your account.")
                BulletPoint("You must be at least the minimum age required in your jurisdiction to use the App (commonly 13 or older).")
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 4,
                icon = Icons.Filled.Cloud,
                title = "User Content",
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
                    text = "If the App allows you to submit, upload, or post content (\"User Content\"), you retain ownership of your User Content but give the App a license to use it to operate the service (e.g., store, display, transmit). You agree not to post illegal, infringing, or harmful content.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 5,
                icon = Icons.Filled.Block,
                title = "Prohibited Conduct",
                expanded = expandedSections.contains(5),
                onToggle = {
                    expandedSections = if (expandedSections.contains(5)) {
                        expandedSections - 5
                    } else {
                        expandedSections + 5
                    }
                }
            ) {
                BulletPoint("Impersonating others or creating multiple accounts to abuse the service.")
                BulletPoint("Using the App to harass, spam, or harm other users.")
                BulletPoint("Reverse engineering, modifying, or attempting to extract source code from the App.")
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 6,
                icon = Icons.Filled.AccountCircle,
                title = "Accounts and Termination",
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
                    text = "We may suspend or terminate your access for violations of these Terms or for other lawful reasons. On termination, your right to use the App ends but any accrued rights and obligations remain enforceable.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 7,
                icon = Icons.Filled.Copyright,
                title = "Intellectual Property",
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
                    text = "The App and its original content, features, and functionality are and will remain the exclusive property of TrackEasy or its licensors. You may not copy, modify, or distribute the App except as expressly permitted in writing.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 8,
                icon = Icons.Filled.Handshake,
                title = "Third-Party Services",
                expanded = expandedSections.contains(8),
                onToggle = {
                    expandedSections = if (expandedSections.contains(8)) {
                        expandedSections - 8
                    } else {
                        expandedSections + 8
                    }
                }
            ) {
                Text(
                    text = "The App may display or link to third-party services (e.g., payment providers, analytics). Your use of those services is governed by their terms and privacy policies. We are not responsible for third-party content or practices.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 9,
                icon = Icons.Filled.Warning,
                title = "Disclaimer of Warranties",
                expanded = expandedSections.contains(9),
                onToggle = {
                    expandedSections = if (expandedSections.contains(9)) {
                        expandedSections - 9
                    } else {
                        expandedSections + 9
                    }
                }
            ) {
                Text(
                    text = "THE APP IS PROVIDED \"AS IS\" AND \"AS AVAILABLE\" WITHOUT WARRANTIES OF ANY KIND, EITHER EXPRESS OR IMPLIED. TO THE MAXIMUM EXTENT PERMITTED BY LAW, WE DISCLAIM ALL WARRANTIES, INCLUDING MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE, AND NON-INFRINGEMENT.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 10,
                icon = Icons.Filled.Shield,
                title = "Limitation of Liability",
                expanded = expandedSections.contains(10),
                onToggle = {
                    expandedSections = if (expandedSections.contains(10)) {
                        expandedSections - 10
                    } else {
                        expandedSections + 10
                    }
                }
            ) {
                Text(
                    text = "TO THE MAXIMUM EXTENT PERMITTED BY LAW, IN NO EVENT WILL TRACKEASY OR ITS AFFILIATES BE LIABLE FOR ANY INDIRECT, INCIDENTAL, SPECIAL, CONSEQUENTIAL OR PUNITIVE DAMAGES ARISING OUT OF OR RELATED TO YOUR USE OF THE APP. OUR AGGREGATE LIABILITY FOR DIRECT DAMAGES WILL NOT EXCEED THE AMOUNT YOU PAID US (IF ANY) IN THE PRIOR TWELVE MONTHS.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 11,
                icon = Icons.Filled.Balance,
                title = "Indemnification",
                expanded = expandedSections.contains(11),
                onToggle = {
                    expandedSections = if (expandedSections.contains(11)) {
                        expandedSections - 11
                    } else {
                        expandedSections + 11
                    }
                }
            ) {
                Text(
                    text = "You agree to indemnify, defend, and hold harmless TrackEasy and its affiliates from any claims, liabilities, damages, losses, and expenses arising from your use of the App or violation of these Terms.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpandableSection(
                index = 12,
                icon = Icons.Filled.Gavel,
                title = "Governing Law",
                expanded = expandedSections.contains(12),
                onToggle = {
                    expandedSections = if (expandedSections.contains(12)) {
                        expandedSections - 12
                    } else {
                        expandedSections + 12
                    }
                }
            ) {
                Text(
                    text = "These Terms are governed by the laws of the United States (or replace with your jurisdiction). Any disputes will be resolved in the courts of the applicable jurisdiction unless otherwise agreed.",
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
                        text = "If you have questions about these Terms, please contact us:",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = {
                            val subject = Uri.encode("TrackEasy - Terms of Use Inquiry")
                            val body = Uri.encode("Hello TrackEasy team,\n\nI have a question about the Terms of Use:\n\n")
                            val mailUri = Uri.parse("mailto:$supportEmail?subject=$subject&body=$body")
                            val intent = Intent(Intent.ACTION_SENDTO, mailUri)
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    ) {
                        Icon(
                            Icons.Filled.Email,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(supportEmail)
                    }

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