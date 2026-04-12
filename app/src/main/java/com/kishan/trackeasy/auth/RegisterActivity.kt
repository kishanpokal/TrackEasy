package com.kishan.trackeasy.auth
import com.kishan.trackeasy.R

import com.kishan.trackeasy.legal.TermsOfUseActivity

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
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

        // Edge-to-edge + Dark system bars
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
    val keyboardController = LocalSoftwareKeyboardController.current

    val db = FirebaseFirestore.getInstance()

    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var termsChecked by remember { mutableStateOf(false) }

    var usernameStatus by remember { mutableStateOf("idle") }
    var emailStatus by remember { mutableStateOf("idle") }
    var emailError by remember { mutableStateOf<String?>(null) }

    var usernameCheckJob by remember { mutableStateOf<Job?>(null) }
    var emailCheckJob by remember { mutableStateOf<Job?>(null) }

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
        RegisterAnimatedBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isTablet) Arrangement.Center else Arrangement.Top
        ) {
            // Adaptive Container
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
                    .padding(horizontal = 24.dp, vertical = 32.dp)
            }

            AnimatedContent(
                targetState = uiState is RegisterUiState.Success,
                transitionSpec = {
                    fadeIn(animationSpec = tween(600)) togetherWith fadeOut(animationSpec = tween(300))
                }, label = "Register State Transition",
                modifier = containerModifier
            ) { isSuccess ->
                if (isSuccess) {
                    // --- SUCCESS SCREEN ---
                    SuccessContent(email = email, onRegisterSuccess = onRegisterSuccess)
                } else {
                    // --- REGISTRATION FORM ---
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {

                        // 1. Header Section
                        RegisterStaggeredEntry(visible = startAnimations, delay = 100) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Surface(
                                    modifier = Modifier.size(72.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.wallet_logo),
                                        contentDescription = null,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = "Create Account",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Start tracking your financial journey",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(32.dp))

                        // 2. Input Fields Section
                        RegisterStaggeredEntry(visible = startAnimations, delay = 200) {
                            Column {
                                // Username
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { new ->
                                        username = new
                                        usernameStatus = "idle"
                                        usernameCheckJob?.cancel()
                                        if (new.trim().isNotEmpty()) {
                                            usernameCheckJob = scope.launch {
                                                delay(800) // Slightly faster feedback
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
                                    leadingIcon = { Icon(Icons.Default.AccountCircle, null, tint = MaterialTheme.colorScheme.primary) },
                                    trailingIcon = { FieldStatusIcon(usernameStatus) },
                                    isError = usernameStatus == "taken",
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(Modifier.height(16.dp))

                                // Email
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { new ->
                                        email = new
                                        emailError = null
                                        emailStatus = "idle"
                                        emailCheckJob?.cancel()
                                        if (new.trim().isNotEmpty()) {
                                            emailCheckJob = scope.launch {
                                                delay(800)
                                                val trimmed = new.trim()
                                                val isValid = android.util.Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()
                                                if (!isValid) {
                                                    emailError = "Invalid email format"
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
                                    leadingIcon = { Icon(Icons.Default.Email, null, tint = MaterialTheme.colorScheme.primary) },
                                    trailingIcon = { FieldStatusIcon(emailStatus) },
                                    isError = emailError != null || emailStatus == "taken",
                                    supportingText = {
                                        emailError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                            ?: if (emailStatus == "taken") Text("Email already registered", color = MaterialTheme.colorScheme.error) else null
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // 3. Password Section
                        RegisterStaggeredEntry(visible = startAnimations, delay = 300) {
                            Column {
                                var passwordVisible by remember { mutableStateOf(false) }
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password") },
                                    leadingIcon = { Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary) },
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                                        }
                                    },
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(Modifier.height(16.dp))

                                var confirmVisible by remember { mutableStateOf(false) }
                                OutlinedTextField(
                                    value = confirmPassword,
                                    onValueChange = { confirmPassword = it },
                                    label = { Text("Confirm Password") },
                                    leadingIcon = { Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary) },
                                    trailingIcon = {
                                        IconButton(onClick = { confirmVisible = !confirmVisible }) {
                                            Icon(if (confirmVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                                        }
                                    },
                                    visualTransformation = if (confirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = {
                                        keyboardController?.hide()
                                        if (termsChecked) viewModel.registerUser(username, email, password, confirmPassword, true)
                                        else Toast.makeText(context, "Please accept Terms & Conditions", Toast.LENGTH_SHORT).show()
                                    }),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // 4. Terms & Actions
                        RegisterStaggeredEntry(visible = startAnimations, delay = 400) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { termsChecked = !termsChecked }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Checkbox(
                                        checked = termsChecked,
                                        onCheckedChange = { termsChecked = it },
                                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("I accept the ", style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        "Terms & Conditions",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            context.startActivity(Intent(context, TermsOfUseActivity::class.java))
                                        }
                                    )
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
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    if (uiState is RegisterUiState.Loading) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Create Account", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))

                        // 5. Footer
                        RegisterStaggeredEntry(visible = startAnimations, delay = 500) {
                            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                                Text("Already have an account?", style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Log In",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { onBackToLogin() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Error Handling Toast
        if (uiState is RegisterUiState.Error) {
            LaunchedEffect(uiState) {
                Toast.makeText(context, (uiState as RegisterUiState.Error).message, Toast.LENGTH_LONG).show()
                viewModel.resetUiState()
            }
        }
    }
}

@Composable
private fun FieldStatusIcon(status: String) {
    when (status) {
        "checking" -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        "available" -> Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50))
        "taken" -> Icon(Icons.Default.Cancel, null, tint = Color(0xFFD32F2F))
    }
}

@Composable
private fun SuccessContent(email: String, onRegisterSuccess: () -> Unit) {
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(250.dp)
                .scale(pulseScale)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val checkScale = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                checkScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 200f)
                )
            }

            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Success",
                tint = Color(0xFF4CAF50),
                modifier = Modifier
                    .size(100.dp)
                    .scale(checkScale.value)
            )

            Spacer(modifier = Modifier.height(32.dp))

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
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Please check your junk or spam folder if you don't see it.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Verification link sent to",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                    )
                    Text(
                        text = email,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        LaunchedEffect(Unit) {
            delay(3000)
            onRegisterSuccess()
        }
    }
}

@Composable
private fun RegisterStaggeredEntry(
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
private fun RegisterAnimatedBackground() {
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
            center = androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.8f) // Placed bottom-left for variety
        )
    }
}