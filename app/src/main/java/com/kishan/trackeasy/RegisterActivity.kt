package com.kishan.trackeasy

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.ui.theme.TrackEasyTheme
import com.kishan.trackeasy.viewmodel.RegisterUiState
import com.kishan.trackeasy.viewmodel.RegisterViewModel
import com.kishan.trackeasy.viewmodel.ThemeViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class RegisterActivity : ComponentActivity() {
    private val themeViewModel: ThemeViewModel by viewModels()
    private val registerViewModel: RegisterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // DARK NAVIGATION BAR + STATUS BAR (same as Login)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.navigationBarColor = android.graphics.Color.BLACK
        window.statusBarColor = android.graphics.Color.TRANSPARENT

        val insetsController = WindowInsetsControllerCompat(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false

        setContent {
            val themeMode by themeViewModel.themeMode.collectAsState()
            TrackEasyTheme(themeMode = themeMode, dynamicColor = false) {
                RegisterScreen(
                    viewModel = registerViewModel,
                    onRegisterSuccess = {
                        startActivity(Intent(this@RegisterActivity, LoginActivity::class.java))
                        finish()
                    },
                    onBackToLogin = {
                        startActivity(Intent(this@RegisterActivity, LoginActivity::class.java))
                        finish()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun RegisterScreen(
    viewModel: RegisterViewModel,
    onRegisterSuccess: () -> Unit,
    onBackToLogin: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val db = FirebaseFirestore.getInstance()
    val auth = FirebaseAuth.getInstance()

    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    // NEW: terms checkbox state
    var termsChecked by remember { mutableStateOf(false) }

    var usernameStatus by remember { mutableStateOf("idle") }
    var emailStatus by remember { mutableStateOf("idle") }
    var emailError by remember { mutableStateOf<String?>(null) }

    var usernameCheckJob by remember { mutableStateOf<Job?>(null) }
    var emailCheckJob by remember { mutableStateOf<Job?>(null) }

    val colorScheme = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .verticalScroll(rememberScrollState())
    ) {
        AnimatedContent(
            targetState = uiState,
            transitionSpec = {
                fadeIn(animationSpec = tween(600)) togetherWith fadeOut(animationSpec = tween(300))
            }, label = "Register State"
        ) { state ->
            when (state) {
                is RegisterUiState.Success -> {
                    // BEAUTIFUL ANIMATED SUCCESS SCREEN
                    val infiniteTransition = rememberInfiniteTransition()
                    val pulseScale by infiniteTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.15f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1400, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ), label = "pulse"
                    )

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        // Pulsing background circle
                        Box(
                            modifier = Modifier
                                .size(300.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(colorScheme.primary.copy(alpha = 0.15f))
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            // Animated Checkmark
                            val checkScale = remember { Animatable(0f) }
                            LaunchedEffect(Unit) {
                                checkScale.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = 200f
                                    )
                                )
                            }

                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Success",
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier
                                    .size(120.dp)
                                    .scale(checkScale.value)
                            )

                            Spacer(modifier = Modifier.height(32.dp))

                            // Animated Text Reveal
                            var textVisible by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                delay(400)
                                textVisible = true
                            }

                            AnimatedVisibility(
                                visible = textVisible,
                                enter = fadeIn(tween(800)) + slideInVertically(tween(600))
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Account Created!",
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Verification link sent to",
                                        fontSize = 16.sp,
                                        color = colorScheme.onBackground.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = email,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Auto redirect
                        LaunchedEffect(Unit) {
                            delay(2800)
                            onRegisterSuccess()
                        }
                    }
                }

                else -> {
                    // NORMAL REGISTER FORM
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.wallet_logo),
                            contentDescription = "App Logo",
                            modifier = Modifier.size(90.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "TrackEasy",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary,
                            modifier = Modifier.padding(bottom = 32.dp)
                        )

                        // Username Field
                        OutlinedTextField(
                            value = username,
                            onValueChange = { new ->
                                username = new
                                usernameStatus = "idle"
                                usernameCheckJob?.cancel()
                                if (new.trim().isNotEmpty()) {
                                    usernameCheckJob = scope.launch {
                                        delay(1200)
                                        usernameStatus = "checking"
                                        try {
                                            val exists = db.collection("usernames")
                                                .document(new.trim().lowercase()).get().await().exists()
                                            usernameStatus = if (exists) "taken" else "available"
                                        } catch (e: Exception) {
                                            usernameStatus = "idle"
                                        }
                                    }
                                }
                            },
                            label = { Text("Username") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.AccountCircle, null) },
                            trailingIcon = {
                                when (usernameStatus) {
                                    "checking" -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    "available" -> Icon(Icons.Default.Check, null, tint = Color(0xFF4CAF50))
                                    "taken" -> Icon(Icons.Default.Close, null, tint = Color(0xFFD32F2F))
                                    else -> {}
                                }
                            },
                            isError = usernameStatus == "taken",
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(16.dp))

                        // Email Field
                        OutlinedTextField(
                            value = email,
                            onValueChange = { new ->
                                email = new
                                emailError = null
                                emailStatus = "idle"
                                emailCheckJob?.cancel()
                                if (new.trim().isNotEmpty()) {
                                    emailCheckJob = scope.launch {
                                        delay(1200)
                                        val trimmed = new.trim()
                                        val isValid = android.util.Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()
                                        if (!isValid) {
                                            emailError = "Invalid email format"
                                            emailStatus = "idle"
                                            return@launch
                                        }
                                        emailStatus = "checking"
                                        try {
                                            val exists = db.collection("emails")
                                                .document(trimmed.lowercase()).get().await().exists()
                                            emailStatus = if (exists) "taken" else "available"
                                        } catch (e: Exception) {
                                            emailStatus = "idle"
                                        }
                                    }
                                }
                            },
                            label = { Text("Email") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Email, null) },
                            isError = emailError != null || emailStatus == "taken",
                            supportingText = {
                                emailError?.let { Text(it, color = colorScheme.error) }
                                    ?: if (emailStatus == "taken") Text("Email already registered", color = colorScheme.error) else null
                            },
                            trailingIcon = {
                                when (emailStatus) {
                                    "checking" -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    "available" -> Icon(Icons.Default.Check, null, tint = Color(0xFF4CAF50))
                                    "taken" -> Icon(Icons.Default.Close, null, tint = Color(0xFFD32F2F))
                                    else -> {}
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(16.dp))

                        // Password Field
                        var passwordVisible by remember { mutableStateOf(false) }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            leadingIcon = { Icon(Icons.Default.Lock, null) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, null)
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(16.dp))

                        // Confirm Password
                        var confirmVisible by remember { mutableStateOf(false) }
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text("Confirm Password") },
                            visualTransformation = if (confirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                focusManager.clearFocus()
                                // only attempt register if termsChecked true
                                if (termsChecked) viewModel.registerUser(username, email, password, confirmPassword, termsAccepted = true)
                                else Toast.makeText(context, "Please accept Terms & Conditions", Toast.LENGTH_SHORT).show()
                            }),
                            leadingIcon = { Icon(Icons.Default.Lock, null) },
                            trailingIcon = {
                                IconButton(onClick = { confirmVisible = !confirmVisible }) {
                                    Icon(if (confirmVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, null)
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(16.dp))

                        // TERMS checkbox + link
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    // toggle checkbox when row clicked
                                    termsChecked = !termsChecked
                                }
                        ) {
                            Checkbox(
                                checked = termsChecked,
                                onCheckedChange = { termsChecked = it },
                                colors = CheckboxDefaults.colors(checkedColor = colorScheme.primary)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("I accept the ", color = colorScheme.onBackground)
                            Text(
                                "Terms & Conditions",
                                color = colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    // Open Terms page (Activity) — replace if your route differs
                                    val intent = Intent(context, TermsOfUseActivity::class.java)
                                    context.startActivity(intent)
                                }
                            )
                            Spacer(Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(24.dp))

                        Button(
                            onClick = {
                                if (!termsChecked) {
                                    Toast.makeText(context, "Please accept Terms & Conditions", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                viewModel.registerUser(username, email, password, confirmPassword, termsAccepted = termsChecked)
                            },
                            enabled = uiState !is RegisterUiState.Loading && termsChecked,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (uiState is RegisterUiState.Loading) {
                                CircularProgressIndicator(color = colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                            } else {
                                Text("Register", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                            Text("Already have an account?", fontSize = 14.sp, color = colorScheme.onBackground)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Login",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colorScheme.primary,
                                modifier = Modifier.clickable { onBackToLogin() }
                            )
                        }
                    }
                }
            }
        }

        // Error Toast
        if (uiState is RegisterUiState.Error) {
            LaunchedEffect(uiState) {
                Toast.makeText(context, (uiState as RegisterUiState.Error).message, Toast.LENGTH_LONG).show()
                viewModel.resetUiState()
            }
        }
    }
}
