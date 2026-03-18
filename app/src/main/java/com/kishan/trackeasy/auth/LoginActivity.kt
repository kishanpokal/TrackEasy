package com.kishan.trackeasy.auth
import com.kishan.trackeasy.R

import com.kishan.trackeasy.home.MainActivity
import com.kishan.trackeasy.legal.TermsOfUseActivity
import com.kishan.trackeasy.onboarding.OnboardingActivity

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import com.kishan.trackeasy.viewmodel.LoginViewModel
import com.kishan.trackeasy.viewmodel.LoginUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class LoginActivity : ComponentActivity() {

    private val viewModel: LoginViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()

    private var pendingAccount: GoogleSignInAccount? = null
    private var pendingGoogleClient: GoogleSignInClient? = null

    // Google Sign-in Launcher
    private val googleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            if (task.isSuccessful) {
                val account = task.result
                lifecycleScope.launch {
                    handleGoogleAccountAfterSelection(account)
                }
            } else {
                viewModel.updateUiState(LoginUiState.Error("Google Sign-in failed"))
            }
        }

    // Terms Launcher
    private val termsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { _: ActivityResult ->
            pendingAccount?.let { acct ->
                pendingGoogleClient?.let { client ->
                    showTermsAcceptanceDialogForGoogle(acct, client)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        val googleSignInClient = GoogleSignIn.getClient(this, gso)

        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()

            TrackEasyTheme(themeMode = themeMode, dynamicColor = false) {
                LoginScreen(
                    viewModel = viewModel,
                    onGoogleSignInClick = {
                        pendingAccount = null
                        pendingGoogleClient = null
                        googleSignInClient.signOut().addOnCompleteListener {
                            googleLauncher.launch(googleSignInClient.signInIntent)
                        }
                    },
                    onForgotPasswordClick = {
                        startActivity(Intent(this, ForgotPasswordActivity::class.java))
                    },
                    onSignUpClick = {
                        startActivity(Intent(this, RegisterActivity::class.java))
                    },
                    onSuccess = { onboardingDone ->
                        startActivity(Intent(this, if (onboardingDone) MainActivity::class.java else OnboardingActivity::class.java))
                        finish()
                    }
                )
            }
        }
    }

    private suspend fun handleGoogleAccountAfterSelection(account: GoogleSignInAccount) {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        val googleSignInClient = GoogleSignIn.getClient(this, gso)

        try {
            val emailRaw = account.email ?: account.id
            val emailKey = emailRaw?.trim()?.lowercase() ?: ""

            if (emailKey.isEmpty()) {
                showTermsAcceptanceDialogForGoogle(account, googleSignInClient)
                return
            }

            val credential = GoogleAuthProvider.getCredential(account.idToken, null)
            val authResult = FirebaseAuth.getInstance().signInWithCredential(credential).await()
            val authUid = authResult.user?.uid

            if (authUid.isNullOrEmpty()) {
                showTermsAcceptanceDialogForGoogle(account, googleSignInClient)
                return
            }

            val userDocSnap = FirebaseFirestore.getInstance().collection("users").document(authUid)
                .get(Source.SERVER)
                .await()

            val termsAcceptedAlready = userDocSnap.exists() && (userDocSnap.getBoolean("termsAccepted") == true)

            if (termsAcceptedAlready) {
                viewModel.loginWithGoogle(account, termsAccepted = false)
            } else {
                showTermsAcceptanceDialogForGoogle(account, googleSignInClient)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Security check failed. Please retry.", Toast.LENGTH_SHORT).show()
            showTermsAcceptanceDialogForGoogle(account, googleSignInClient)
        }
    }

    private fun showTermsAcceptanceDialogForGoogle(account: GoogleSignInAccount, client: GoogleSignInClient) {
        pendingAccount = account
        pendingGoogleClient = client

        AlertDialog.Builder(this)
            .setTitle("Terms of Service")
            .setMessage("To continue using TrackEasy, please accept our terms and conditions.")
            .setPositiveButton("Accept") { _, _ ->
                viewModel.loginWithGoogle(account, termsAccepted = true)
            }
            .setNeutralButton("View Terms") { _, _ ->
                termsLauncher.launch(Intent(this, TermsOfUseActivity::class.java))
            }
            .setNegativeButton("Cancel") { d, _ ->
                client.signOut()
                d.dismiss()
            }
            .show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onGoogleSignInClick: () -> Unit,
    onForgotPasswordClick: () -> Unit,
    onSignUpClick: () -> Unit,
    onSuccess: (Boolean) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val rememberMe by viewModel.rememberMe.collectAsState()
    val savedEmail by viewModel.savedEmail.collectAsState()

    var identifier by remember { mutableStateOf(savedEmail) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Entrance Animations State
    var startAnimations by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(100)
        startAnimations = true
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val maxWidth = maxWidth
        val isTablet = maxWidth > 600.dp

        // Subtle animated background shapes
        AnimatedBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isTablet) Arrangement.Center else Arrangement.Top
        ) {
            // Adaptive Container: Card for tablets, Box for phones
            val containerModifier = if (isTablet) {
                Modifier
                    .width(480.dp)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                    .padding(32.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 48.dp)
            }

            Column(
                modifier = containerModifier,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Logo Section
                StaggeredEntry(visible = startAnimations, delay = 100) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            modifier = Modifier.size(80.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.wallet_logo),
                                contentDescription = null,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Welcome Back",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Track your wealth with ease",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(40.dp))

                // 2. Input Fields Section
                StaggeredEntry(visible = startAnimations, delay = 200) {
                    Column {
                        OutlinedTextField(
                            value = identifier,
                            onValueChange = { identifier = it },
                            label = { Text("Email or Username") },
                            leadingIcon = { Icon(Icons.Default.AlternateEmail, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            leadingIcon = { Icon(Icons.Default.Fingerprint, null, tint = MaterialTheme.colorScheme.primary) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                keyboardController?.hide()
                                viewModel.loginWithEmailOrUsername(identifier, password)
                            })
                        )
                    }
                }

                // 3. Actions Row
                StaggeredEntry(visible = startAnimations, delay = 300) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = rememberMe,
                                onCheckedChange = { viewModel.toggleRememberMe(it, identifier) }
                            )
                            Text("Remember", style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurface)
                        }
                        TextButton(onClick = onForgotPasswordClick) {
                            Text("Forgot Password?", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                // 4. Primary Buttons
                StaggeredEntry(visible = startAnimations, delay = 400) {
                    Column {
                        Button(
                            onClick = { viewModel.loginWithEmailOrUsername(identifier, password) },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            enabled = uiState !is LoginUiState.Loading
                        ) {
                            if (uiState is LoginUiState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Text("Sign In", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        OutlinedButton(
                            onClick = onGoogleSignInClick,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Image(painter = painterResource(id = R.drawable.ic_google_logo), contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Continue with Google", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                Spacer(Modifier.height(32.dp))

                // 5. Footer
                StaggeredEntry(visible = startAnimations, delay = 500) {
                    Row {
                        Text("New to TrackEasy?", style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Create Account",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(onClick = onSignUpClick)
                        )
                    }
                }
            }
        }

        // Overlay for Success/Error Handling
        HandleUiState(uiState, viewModel, onSuccess)
    }
}

@Composable
fun StaggeredEntry(
    visible: Boolean,
    delay: Int,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { 40 },
            animationSpec = tween(durationMillis = 600, delayMillis = delay, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 600, delayMillis = delay))
    ) {
        content()
    }
}

@Composable
fun AnimatedBackground() {
    val infiniteTransition = rememberInfiniteTransition()
    val color1 by infiniteTransition.animateColor(
        initialValue = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
        targetValue = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f),
        animationSpec = infiniteRepeatable(tween(5000), RepeatMode.Reverse)
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
            brush = Brush.radialGradient(listOf(color1, Color.Transparent)),
            radius = size.maxDimension * 0.6f,
            center = androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.1f)
        )
    }
}

@Composable
fun HandleUiState(uiState: LoginUiState, viewModel: LoginViewModel, onSuccess: (Boolean) -> Unit) {
    when (uiState) {
        is LoginUiState.Success -> {
            LaunchedEffect(Unit) { onSuccess(uiState.onboardingDone) }
        }
        is LoginUiState.Error -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(uiState) {
                Toast.makeText(context, uiState.message, Toast.LENGTH_SHORT).show()
                viewModel.updateUiState(LoginUiState.Idle)
            }
        }
        else -> Unit
    }
}