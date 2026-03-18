package com.kishan.trackeasy.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.models.Country
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun UsernameSheetContent(
        currentUsername: String,
        onDismiss: () -> Unit,
        onUsernameUpdated: (String) -> Unit
) {
        val db = FirebaseFirestore.getInstance()
        val auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid ?: ""
        val context = androidx.compose.ui.platform.LocalContext.current
        val coroutineScope = rememberCoroutineScope()

        var newName by remember { mutableStateOf(currentUsername) }
        var usernameAvailable by remember { mutableStateOf(true) }
        var checkingUsername by remember { mutableStateOf(false) }
        var isLoading by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        // Debounced availability check
        LaunchedEffect(newName) {
                if (newName.isNotBlank() && newName.trim() != currentUsername.trim()) {
                        checkingUsername = true
                        kotlinx.coroutines.delay(500) // debounce
                        try {
                                val lowerNew = newName.trim().lowercase()
                                val doc =
                                        db.collection("usernames").document(lowerNew).get().await()
                                // Available if doc doesn't exist, or if it's our own
                                usernameAvailable = !doc.exists() || doc.getString("uid") == uid
                        } catch (e: Exception) {
                                usernameAvailable = true // fail-open for availability
                        }
                        checkingUsername = false
                } else {
                        usernameAvailable = true
                        checkingUsername = false
                }
        }

        Column(
                modifier =
                        Modifier.fillMaxWidth()
                                .padding(
                                        bottom =
                                                WindowInsets.navigationBars
                                                        .asPaddingValues()
                                                        .calculateBottomPadding()
                                )
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
                Text(
                        "Choose a unique username for your account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                        value = newName,
                        onValueChange = {
                                newName = it
                                errorMessage = null
                        },
                        label = { Text("New Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        isError = !usernameAvailable || errorMessage != null,
                        supportingText = {
                                when {
                                        checkingUsername ->
                                                Text(
                                                        "Checking availability…",
                                                        color = MaterialTheme.colorScheme.primary
                                                )
                                        !usernameAvailable ->
                                                Text(
                                                        "Username is already taken",
                                                        color = MaterialTheme.colorScheme.error
                                                )
                                        errorMessage != null ->
                                                Text(
                                                        errorMessage!!,
                                                        color = MaterialTheme.colorScheme.error
                                                )
                                }
                        },
                        shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                        OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f).height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                enabled = !isLoading
                        ) { Text("Cancel", fontSize = 16.sp) }

                        Button(
                                onClick = {
                                        if (isLoading || uid.isBlank()) return@Button
                                        val trimmed = newName.trim()
                                        if (trimmed.length < 3) {
                                                errorMessage =
                                                        "Username must be at least 3 characters"
                                                return@Button
                                        }
                                        isLoading = true
                                        coroutineScope.launch {
                                                try {
                                                        val oldLower =
                                                                currentUsername.trim().lowercase()
                                                        val newLower = trimmed.lowercase()
                                                        val userEmail =
                                                                auth.currentUser?.email ?: ""

                                                        // Atomic batch: update user doc + delete
                                                        // old username + create new username
                                                        db
                                                                .runBatch { batch ->
                                                                        // Update users/{uid}
                                                                        batch.update(
                                                                                db.collection(
                                                                                                "users"
                                                                                        )
                                                                                        .document(
                                                                                                uid
                                                                                        ),
                                                                                mapOf(
                                                                                        "username" to
                                                                                                trimmed,
                                                                                        "username_lower" to
                                                                                                newLower
                                                                                )
                                                                        )

                                                                        // Delete old usernames/
                                                                        // entry (if different)
                                                                        if (oldLower != newLower) {
                                                                                batch.delete(
                                                                                        db.collection(
                                                                                                        "usernames"
                                                                                                )
                                                                                                .document(
                                                                                                        oldLower
                                                                                                )
                                                                                )
                                                                                // Create new
                                                                                // usernames/ entry
                                                                                batch.set(
                                                                                        db.collection(
                                                                                                        "usernames"
                                                                                                )
                                                                                                .document(
                                                                                                        newLower
                                                                                                ),
                                                                                        mapOf(
                                                                                                "uid" to
                                                                                                        uid,
                                                                                                "email" to
                                                                                                        userEmail,
                                                                                                "email_lower" to
                                                                                                        userEmail
                                                                                                                .lowercase()
                                                                                        )
                                                                                )
                                                                        }
                                                                }
                                                                .await()

                                                        Toast.makeText(
                                                                        context,
                                                                        "Username updated!",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                        onUsernameUpdated(trimmed)
                                                } catch (e: Exception) {
                                                        errorMessage =
                                                                "Failed to update: ${e.message}"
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
                                },
                                modifier = Modifier.weight(1f).height(52.dp),
                                enabled =
                                        !isLoading &&
                                                newName.isNotBlank() &&
                                                newName.trim() != currentUsername.trim() &&
                                                usernameAvailable &&
                                                !checkingUsername,
                                shape = RoundedCornerShape(14.dp)
                        ) {
                                if (isLoading) {
                                        CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                        )
                                } else {
                                        Text("Save", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                        }
                }
        }
}

@Composable
fun CountryScreen(
        currentCountry: String,
        countries: List<Country>,
        onBack: () -> Unit,
        onCountrySelected: (Country) -> Unit
) {
        var searchQuery by remember { mutableStateOf("") }
        val filteredCountries =
                remember(searchQuery, countries) {
                        if (searchQuery.isBlank()) countries
                        else countries.filter { it.name.contains(searchQuery, true) }
                }

        Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search Country...") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        modifier =
                                Modifier.fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors =
                                OutlinedTextFieldDefaults.colors(
                                        unfocusedContainerColor =
                                                MaterialTheme.colorScheme.surfaceVariant.copy(
                                                        alpha = 0.3f
                                                ),
                                        unfocusedBorderColor = Color.Transparent
                                )
                )

                LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                        items(filteredCountries) { countryObj ->
                                val isSelected = countryObj.name == currentCountry
                                Surface(
                                        onClick = {
                                                // Keep your DB update logic here
                                                onCountrySelected(countryObj)
                                                onBack()
                                        },
                                        color =
                                                if (isSelected)
                                                        MaterialTheme.colorScheme.primaryContainer
                                                                .copy(alpha = 0.3f)
                                                else Color.Transparent,
                                ) {
                                        Row(
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .padding(
                                                                        horizontal = 24.dp,
                                                                        vertical = 16.dp
                                                                ),
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Text(
                                                        countryObj.code,
                                                        fontSize = 24.sp,
                                                        modifier = Modifier.padding(end = 16.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                                countryObj.name,
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .bodyLarge,
                                                                fontWeight =
                                                                        if (isSelected)
                                                                                FontWeight.Bold
                                                                        else FontWeight.Normal
                                                        )
                                                        Text(
                                                                countryObj.currency,
                                                                style =
                                                                        MaterialTheme.typography
                                                                                .bodySmall,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                        )
                                                }
                                                if (isSelected)
                                                        Icon(
                                                                Icons.Default.Check,
                                                                tint =
                                                                        MaterialTheme.colorScheme
                                                                                .primary,
                                                                contentDescription = null
                                                        )
                                        }
                                }
                        }
                }
        }
}
