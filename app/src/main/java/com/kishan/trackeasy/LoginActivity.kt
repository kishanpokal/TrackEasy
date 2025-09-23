package com.kishan.trackeasy

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.systemBars
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel

class LoginActivity : ComponentActivity() {

    private val viewModel: LoginViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()
    private val firestore = FirebaseFirestore.getInstance()

    // pending account / client preserved while Terms flow in progress
    private var pendingAccount: com.google.android.gms.auth.api.signin.GoogleSignInAccount? = null
    private var pendingGoogleClient: GoogleSignInClient? = null

    // launcher to open the Google sign-in intent
    private val googleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            if (task.isSuccessful) {
                val account = task.result
                // IMPORTANT: do NOT immediately sign in. Check Firestore first.
                lifecycleScope.launch {
                    handleGoogleAccountAfterSelection(account)
                }
            } else {
                viewModel.updateUiState(LoginUiState.Error("Google Sign-in failed"))
            }
        }

    // launcher to open TermsOfUseActivity and come back
    private val termsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { _: ActivityResult ->
            // When user returns from Terms screen, if there's a pendingAccount we re-show the acceptance dialog.
            pendingAccount?.let { acct ->
                pendingGoogleClient?.let { client ->
                    // re-show dialog so user can Accept or Cancel
                    showTermsAcceptanceDialogForGoogle(acct, client)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge + Dark system bars (status & navigation bar)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Force dark theme on system bars
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.BLACK

        val insetsController = WindowInsetsControllerCompat(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false

        // Google Sign-In Setup
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        val googleSignInClient = GoogleSignIn.getClient(this, gso)

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val rememberMe by viewModel.rememberMe.collectAsState()
            val savedEmail by viewModel.savedEmail.collectAsState()
            val themeMode by themeViewModel.themeMode.collectAsState()

            var identifier by remember { mutableStateOf(savedEmail) }
            var password by remember { mutableStateOf("") }
            var passwordVisible by remember { mutableStateOf(false) }

            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current

            TrackEasyTheme(themeMode = themeMode, dynamicColor = false) {
                val colorScheme = MaterialTheme.colorScheme

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colorScheme.background)
                        .windowInsetsPadding(WindowInsets.systemBars) // Respects system bars
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Logo & Title
                        Image(
                            painter = painterResource(id = R.drawable.wallet_logo),
                            contentDescription = "App Logo",
                            modifier = Modifier
                                .size(120.dp)
                                .padding(bottom = 16.dp)
                        )
                        Text(
                            text = "TrackEasy",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary
                        )

                        Spacer(Modifier.height(48.dp))

                        // Email / Username field
                        OutlinedTextField(
                            value = identifier,
                            onValueChange = { identifier = it },
                            label = { Text("Email or Username") },
                            leadingIcon = { Icon(Icons.Default.Person, null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colorScheme.primary,
                                focusedLabelColor = colorScheme.primary,
                                cursorColor = colorScheme.primary
                            )
                        )

                        Spacer(Modifier.height(16.dp))

                        // Password field
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            leadingIcon = { Icon(Icons.Default.Lock, null) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = null
                                    )
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None
                            else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    keyboardController?.hide()
                                    viewModel.loginWithEmailOrUsername(identifier, password)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colorScheme.primary,
                                focusedLabelColor = colorScheme.primary,
                                cursorColor = colorScheme.primary
                            )
                        )

                        Spacer(Modifier.height(12.dp))

                        // Remember Me + Forgot Password
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = rememberMe,
                                onCheckedChange = { viewModel.toggleRememberMe(it, identifier) },
                                colors = CheckboxDefaults.colors(checkedColor = colorScheme.primary)
                            )
                            Text("Remember Me", color = colorScheme.onBackground)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "Forgot Password?",
                                color = colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable {
                                    startActivity(Intent(this@LoginActivity, ForgotPasswordActivity::class.java))
                                }
                            )
                        }

                        Spacer(Modifier.height(32.dp))

                        // Login Button
                        Button(
                            onClick = { viewModel.loginWithEmailOrUsername(identifier, password) },
                            enabled = uiState !is LoginUiState.Loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        ) {
                            if (uiState is LoginUiState.Loading) {
                                CircularProgressIndicator(
                                    color = colorScheme.onPrimary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(24.dp)
                                )
                            } else {
                                Text("LOGIN", fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Google Login
                        OutlinedButton(
                            onClick = {
                                // clear any pending references then launch sign in
                                pendingAccount = null
                                pendingGoogleClient = null
                                googleSignInClient.signOut().addOnCompleteListener {
                                    googleLauncher.launch(googleSignInClient.signInIntent)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            border = BorderStroke(1.5.dp, colorScheme.outline)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_google_logo),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text("Continue with Google", color = colorScheme.onSurface)
                        }

                        Spacer(Modifier.height(24.dp))

                        // Sign up link
                        Row {
                            Text("Don't have an account? ", color = colorScheme.onBackground)
                            Text(
                                "Sign up",
                                color = colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    startActivity(Intent(this@LoginActivity, RegisterActivity::class.java))
                                }
                            )
                        }

                        Spacer(Modifier.height(32.dp))
                    }

                    // Full-screen loading overlay
                    if (uiState is LoginUiState.Loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colorScheme.background.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = colorScheme.primary)
                        }
                    }
                }

                // Navigation after success
                when (uiState) {
                    is LoginUiState.Success -> {
                        val onboardingDone = (uiState as LoginUiState.Success).onboardingDone
                        LaunchedEffect(Unit) {
                            startActivity(
                                Intent(
                                    this@LoginActivity,
                                    if (onboardingDone) MainActivity::class.java else OnboardingActivity::class.java
                                )
                            )
                            finish()
                        }
                    }
                    is LoginUiState.Error -> {
                        LaunchedEffect(uiState) {
                            Toast.makeText(
                                this@LoginActivity,
                                (uiState as LoginUiState.Error).message,
                                Toast.LENGTH_LONG
                            ).show()
                            viewModel.updateUiState(LoginUiState.Idle)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    /**
     * After Google account selection:
     *  - sign in with Google credential to get canonical uid
     *  - check Firestore users/{uid} from server for termsAccepted
     *  - if already accepted -> proceed without dialog
     *  - otherwise show dialog; on Accept: call viewModel.loginWithGoogle(account, termsAccepted = true)
     */
    private suspend fun handleGoogleAccountAfterSelection(
        account: com.google.android.gms.auth.api.signin.GoogleSignInAccount
    ) {
        // get client for signOut in cancel path (unchanged)
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        val googleSignInClient = GoogleSignIn.getClient(this, gso)

        try {
            // 0) Basic normalization and quick guard
            val emailRaw = account.email ?: account.id
            val emailKey = emailRaw?.trim()?.lowercase() ?: ""
            // If we don't have an email at all, fall back to showing terms (preserve existing behavior)
            if (emailKey.isEmpty()) {
                pendingAccount = account
                pendingGoogleClient = googleSignInClient
                showTermsAcceptanceDialogForGoogle(account, googleSignInClient)
                return
            }

            // 1) Sign-in with Google credential to get the canonical UID from Firebase Auth
            // Note: this mirrors what your ViewModel does; we call it first so we have authoritative identity
            val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(account.idToken, null)
            val authResult = com.google.firebase.auth.FirebaseAuth.getInstance()
                .signInWithCredential(credential)
                .await()
            val authUid = authResult.user?.uid ?: com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid

            if (authUid.isNullOrEmpty()) {
                // can't obtain UID — fallback to prior behavior (ask for acceptance)
                pendingAccount = account
                pendingGoogleClient = googleSignInClient
                showTermsAcceptanceDialogForGoogle(account, googleSignInClient)
                return
            }

            // 2) Read authoritative users/{uid} from server to avoid cached / stale reads
            val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            val userDocSnap = firestore.collection("users").document(authUid)
                .get(com.google.firebase.firestore.Source.SERVER)
                .await()

            val termsAcceptedAlready = userDocSnap.exists() && (userDocSnap.getBoolean("termsAccepted") == true)

            if (termsAcceptedAlready) {
                // proceed without showing dialog - keep existing ViewModel path (it will no-op if user exists)
                viewModel.loginWithGoogle(account, termsAccepted = false)
            } else {
                // new user or not accepted yet -> show dialog and only sign in if accepted
                // store pending so Terms -> Accept flow continues as before
                pendingAccount = account
                pendingGoogleClient = googleSignInClient
                showTermsAcceptanceDialogForGoogle(account, googleSignInClient)
            }

        } catch (e: Exception) {
            // If anything fails (network, auth), be conservative: ask for acceptance but notify user
            e.printStackTrace()
            pendingAccount = account
            pendingGoogleClient = googleSignInClient

            // show retry-friendly dialog / or existing Terms acceptance dialog
            // Keep the existing behavior you had: showTermsAcceptanceDialogForGoogle
            // But also show a toast so user knows a network/auth issue happened
            android.widget.Toast.makeText(this, "Network/auth check failed — please retry.", android.widget.Toast.LENGTH_SHORT).show()
            showTermsAcceptanceDialogForGoogle(account, googleSignInClient)
        }
    }


    /**
     * Show a native dialog that forces acceptance of Terms before completing Google sign-in.
     * - "View Terms" opens TermsOfUseActivity (via termsLauncher). When user returns, we re-show this dialog.
     * - "Accept" calls viewModel.loginWithGoogle(account, termsAccepted = true)
     * - "Cancel" signs out of Google client and aborts
     */
    private fun showTermsAcceptanceDialogForGoogle(
        account: com.google.android.gms.auth.api.signin.GoogleSignInAccount,
        googleSignInClient: GoogleSignInClient
    ) {
        // ensure pending references are stored so we can resume if Terms activity opened
        pendingAccount = account
        pendingGoogleClient = googleSignInClient

        val builder = AlertDialog.Builder(this)
        builder.setTitle("Accept Terms & Conditions")
        builder.setMessage("To continue, please review and accept our Terms & Conditions. You must accept to sign in with Google.")
        builder.setPositiveButton("Accept") { _, _ ->
            // proceed with Google login in ViewModel and store acceptance
            // clear pending references since we're proceeding
            pendingAccount = null
            pendingGoogleClient = null
            viewModel.loginWithGoogle(account, termsAccepted = true)
        }
        builder.setNeutralButton("View Terms") { _, _ ->
            // open your Terms activity using the launcher so onReturn we can re-show dialog
            val intent = Intent(this, TermsOfUseActivity::class.java)
            termsLauncher.launch(intent)
        }
        builder.setNegativeButton("Cancel") { dialog, _ ->
            // cancel — sign out of Google client to avoid half-signed-in state
            googleSignInClient.signOut()
            pendingAccount = null
            pendingGoogleClient = null
            dialog.dismiss()
            Toast.makeText(this, "Google sign-in cancelled", Toast.LENGTH_SHORT).show()
        }
        builder.setOnCancelListener {
            googleSignInClient.signOut()
            pendingAccount = null
            pendingGoogleClient = null
        }
        builder.show()
    }
}
