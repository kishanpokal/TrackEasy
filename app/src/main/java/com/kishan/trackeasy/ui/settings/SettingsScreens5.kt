package com.kishan.trackeasy.ui.settings
import com.kishan.trackeasy.home.UserData
import com.kishan.trackeasy.profile.SettingsSheet
import com.kishan.trackeasy.profile.SettingsDest

import com.kishan.trackeasy.legal.PrivacyPolicyActivity
import com.kishan.trackeasy.legal.TermsOfUseActivity
import com.kishan.trackeasy.onboarding.EditOnboardingActivity
import com.kishan.trackeasy.categories.ManageCategoriesActivity
import com.kishan.trackeasy.ai.ui.AiChatActivity
import com.kishan.trackeasy.ai.legacy.ModelManager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun MainSettingsScreen(
        username: String,
        email: String,
        country: String,
        currency: String,
        themeViewModel: ThemeViewModel,
        onNavigateScreen: (SettingsDest) -> Unit,
        onNavigateSheet: (SettingsSheet) -> Unit,
        uid: String,
        context: Context,
        coroutineScope: CoroutineScope,
        db: FirebaseFirestore
) {
        Column(
                modifier =
                        Modifier.fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
        ) {
                EnhancedProfileHeader(username, email)

                SettingsSection(title = "Account Details") {
                        ModernSettingItem(
                                icon = Icons.Outlined.Person,
                                title = "Username",
                                subtitle = username,
                                onClick = { onNavigateSheet(SettingsSheet.Username) }
                        )
                        ModernSettingItem(
                                icon = Icons.Outlined.Email,
                                title = "Email Address",
                                subtitle = email,
                                onClick = { onNavigateSheet(SettingsSheet.Email) }
                        )
                        ModernSettingItem(
                                icon = Icons.Outlined.Lock,
                                title = "Password",
                                subtitle = "Update credentials",
                                showDivider = false,
                                onClick = { onNavigateSheet(SettingsSheet.Password) }
                        )
                }

                SettingsSection(title = "Financial Profile") {
                        ModernSettingItem(
                                icon = Icons.Outlined.Edit,
                                title = "Edit Wallet Setup",
                                subtitle = "Customize financial details",
                                showDivider = false,
                                onClick = {
                                        if (uid.isBlank()) return@ModernSettingItem
                                        coroutineScope.launch {
                                                try {
                                                        val snap =
                                                                db.collection("users")
                                                                        .document(uid)
                                                                        .get()
                                                                        .await()
                                                        // ... [KEEP YOUR EXISTING USER DATA MAPPING
                                                        // LOGIC HERE] ...
                                                        val doc =
                                                                snap.data ?: emptyMap<String, Any>()
                                                        val userData =
                                                                UserData(
                                                                        nickname =
                                                                                doc["nickname"] as?
                                                                                        String
                                                                                        ?: "",
                                                                        tagline =
                                                                                doc["tagline"] as?
                                                                                        String
                                                                                        ?: "",
                                                                        walletName =
                                                                                doc[
                                                                                        "walletName"] as?
                                                                                        String
                                                                                        ?: "",
                                                                        walletColor =
                                                                                doc[
                                                                                        "walletColor"] as?
                                                                                        String
                                                                                        ?: "#FFFFFF",
                                                                        salary =
                                                                                (doc["salary"] as?
                                                                                        Map<
                                                                                                String,
                                                                                                String>)
                                                                                        ?: emptyMap(),
                                                                        salaryDay =
                                                                                (doc[
                                                                                                "salaryDay"] as?
                                                                                                Number)
                                                                                        ?.toInt()
                                                                                        ?: 1,
                                                                        totalSalary =
                                                                                doc["totalSalary"]
                                                                                        ?.toString()
                                                                                        ?: "0",
                                                                        startingBalance =
                                                                                doc[
                                                                                                "startingBalance"]
                                                                                        ?.toString()
                                                                                        ?: "0",
                                                                        currency =
                                                                                doc["currency"] as?
                                                                                        String
                                                                                        ?: "",
                                                                        theme =
                                                                                doc["theme"] as?
                                                                                        String
                                                                                        ?: "light",
                                                                        country =
                                                                                doc["country"] as?
                                                                                        String
                                                                                        ?: "",
                                                                        phone =
                                                                                doc["phone"] as?
                                                                                        String
                                                                                        ?: "",
                                                                        notificationsEnabled =
                                                                                doc[
                                                                                        "notificationsEnabled"] as?
                                                                                        Boolean
                                                                                        ?: true
                                                                )
                                                        val intent =
                                                                Intent(
                                                                                context,
                                                                                EditOnboardingActivity::class
                                                                                        .java
                                                                        )
                                                                        .apply {
                                                                                putExtra(
                                                                                        "EXTRA_USER_DATA",
                                                                                        userData
                                                                                )
                                                                        }
                                                        context.startActivity(intent)
                                                } catch (e: Exception) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Failed to load",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                }
                                        }
                                }
                        )
                }

                SettingsSection(title = "App Preferences") {
                        ModernSettingItem(
                                icon = Icons.Outlined.Public,
                                title = "Country & Region",
                                subtitle = country,
                                onClick = { onNavigateScreen(SettingsDest.Country) }
                        )
                        ModernSettingItem(
                                icon = Icons.Outlined.AttachMoney,
                                title = "Active Currency",
                                subtitle = currency,
                                isClickable = false,
                                onClick = {}
                        )
                        val currentTheme = themeViewModel.themeMode.collectAsState().value
                        ModernSettingItem(
                                icon = Icons.Outlined.Palette,
                                title = "Appearance",
                                subtitle =
                                        if (currentTheme == ThemeMode.DARK) "Dark Mode"
                                        else "Light Mode",
                                onClick = { onNavigateSheet(SettingsSheet.Theme) }
                        )
                        ModernSettingItem(
                                icon = Icons.Outlined.Category,
                                title = "Manage Categories",
                                subtitle = "Customize expense, income & goal categories",
                                onClick = {
                                        context.startActivity(
                                                Intent(context, ManageCategoriesActivity::class.java)
                                        )
                                }
                        )
                        val aiPrefs = context.getSharedPreferences(ModelManager.PREFS_NAME, Context.MODE_PRIVATE)
                        val aiDownloaded = aiPrefs.getBoolean("ai_model_downloaded_$uid", false)
                        ModernSettingItem(
                                icon = Icons.Outlined.AutoAwesome,
                                title = "AI Settings",
                                subtitle = if (aiDownloaded) "On-device AI active â€” tap to manage"
                                           else "Tap to set up on-device AI",
                                showDivider = false,
                                onClick = {
                                        context.startActivity(
                                                Intent(context, AiChatActivity::class.java)
                                        )
                                }
                        )
                }

                SettingsSection(title = "About & Support") {
                        ModernSettingItem(
                                icon = Icons.Outlined.PrivacyTip,
                                title = "Privacy Policy",
                                onClick = {
                                        context.startActivity(
                                                Intent(context, PrivacyPolicyActivity::class.java)
                                        )
                                }
                        )
                        ModernSettingItem(
                                icon = Icons.Outlined.Gavel,
                                title = "Terms of Service",
                                onClick = {
                                        context.startActivity(
                                                Intent(context, TermsOfUseActivity::class.java)
                                        )
                                }
                        )
                        ModernSettingItem(
                                icon = Icons.Outlined.HeadsetMic,
                                title = "Contact Support",
                                showDivider = false,
                                onClick = {
                                        val mailUri = Uri.parse("mailto:trackeasycare@gmail.com")
                                        val emailIntent =
                                                Intent(Intent.ACTION_SENDTO).apply {
                                                        data = mailUri
                                                }
                                        try {
                                                context.startActivity(emailIntent)
                                        } catch (e: Exception) {
                                                Toast.makeText(
                                                                context,
                                                                "No email app",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                        }
                                }
                        )
                }

                LogoutButton { onNavigateSheet(SettingsSheet.Logout) }
                Spacer(Modifier.height(16.dp))
                DeleteAccountButton { onNavigateSheet(SettingsSheet.DeleteAccount) }
                Spacer(Modifier.height(40.dp))
        }
}

