package com.kishan.trackeasy.ui.settings

import com.kishan.trackeasy.auth.LoginActivity

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.ThemeMode
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun ThemeScreen(themeViewModel: ThemeViewModel, onBack: () -> Unit) {
        val currentTheme = themeViewModel.themeMode.collectAsState().value
        val db = FirebaseFirestore.getInstance()
        val auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid ?: ""
        val coroutineScope = rememberCoroutineScope()
        val context = androidx.compose.ui.platform.LocalContext.current
        var isLoading by remember { mutableStateOf(false) }

        Column(
                modifier =
                        Modifier.fillMaxWidth()
                                .padding(
                                        bottom =
                                                WindowInsets.navigationBars
                                                        .asPaddingValues()
                                                        .calculateBottomPadding()
                                )
                                .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
                Text(
                        "Select your preferred app appearance",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                        ThemeOptionCard(
                                icon = Icons.Default.LightMode,
                                label = "Light",
                                isSelected = currentTheme == ThemeMode.LIGHT,
                                enabled = !isLoading,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                        if (isLoading || currentTheme == ThemeMode.LIGHT)
                                                return@ThemeOptionCard
                                        isLoading = true
                                        coroutineScope.launch {
                                                try {
                                                        themeViewModel.setTheme(ThemeMode.LIGHT)
                                                        if (uid.isNotEmpty()) {
                                                                db.collection("users")
                                                                        .document(uid)
                                                                        .update("theme", "light")
                                                                        .await()
                                                        }
                                                        Toast.makeText(
                                                                        context,
                                                                        "Light mode enabled",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                        onBack()
                                                } catch (e: Exception) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Failed: ${e.message}",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } finally {
                                                        isLoading = false
                                                }
                                        }
                                }
                        )

                        ThemeOptionCard(
                                icon = Icons.Default.DarkMode,
                                label = "Dark",
                                isSelected = currentTheme == ThemeMode.DARK,
                                enabled = !isLoading,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                        if (isLoading || currentTheme == ThemeMode.DARK)
                                                return@ThemeOptionCard
                                        isLoading = true
                                        coroutineScope.launch {
                                                try {
                                                        themeViewModel.setTheme(ThemeMode.DARK)
                                                        if (uid.isNotEmpty()) {
                                                                db.collection("users")
                                                                        .document(uid)
                                                                        .update("theme", "dark")
                                                                        .await()
                                                        }
                                                        Toast.makeText(
                                                                        context,
                                                                        "Dark mode enabled",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                        onBack()
                                                } catch (e: Exception) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Failed: ${e.message}",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } finally {
                                                        isLoading = false
                                                }
                                        }
                                }
                        )
                }

                if (isLoading) {
                        CircularProgressIndicator()
                }
        }
}

@Composable
fun LogoutScreen(onBack: () -> Unit) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val coroutineScope = rememberCoroutineScope()
        var isLoading by remember { mutableStateOf(false) }

        Column(
                modifier =
                        Modifier.fillMaxWidth()
                                .padding(
                                        bottom =
                                                WindowInsets.navigationBars
                                                        .asPaddingValues()
                                                        .calculateBottomPadding()
                                )
                                .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
                Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)
                ) {
                        Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(64.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                                MaterialTheme.colorScheme.error
                                                                        .copy(alpha = 0.1f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                Icons.AutoMirrored.Filled.Logout,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(32.dp)
                                        )
                                }

                                Text(
                                        "Sign out of TrackEasy?",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                )

                                Text(
                                        "You'll need to sign in again to access your data.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                )
                        }
                }

                Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                        Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Icon(
                                        Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                        "Your data is safely stored in the cloud and will be available when you sign back in.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        }
                }

                Spacer(modifier = Modifier.weight(1f))

                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                        OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.weight(1f).height(50.dp),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isLoading
                        ) { Text("Cancel", fontSize = 16.sp) }

                        Button(
                                onClick = {
                                        if (isLoading) return@Button
                                        isLoading = true
                                        coroutineScope.launch {
                                                FirebaseAuth.getInstance().signOut()
                                                val intent =
                                                        Intent(context, LoginActivity::class.java)
                                                intent.flags =
                                                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                                                Intent.FLAG_ACTIVITY_CLEAR_TASK
                                                context.startActivity(intent)
                                                if (context is Activity) context.finish()
                                                isLoading = false
                                        }
                                },
                                modifier = Modifier.weight(1f).height(50.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors =
                                        ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error
                                        ),
                                enabled = !isLoading
                        ) {
                                if (isLoading) {
                                        CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                color = MaterialTheme.colorScheme.onError,
                                                strokeWidth = 2.dp
                                        )
                                } else {
                                        Text(
                                                "Sign Out",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.SemiBold
                                        )
                                }
                        }
                }
        }
}
