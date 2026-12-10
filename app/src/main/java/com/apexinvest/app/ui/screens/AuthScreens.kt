package com.apexinvest.app.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexinvest.app.R
import com.apexinvest.app.ui.theme.BrandPurple
import com.apexinvest.app.ui.theme.LocalAppColors
import com.apexinvest.app.viewmodel.AuthState
import com.apexinvest.app.viewmodel.AuthViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

enum class ScreenStep {
    LOGIN, SIGNUP, FORGOT_PASSWORD_REQUEST, VERIFY_REGISTRATION_OTP, VERIFY_RESET_OTP
}

@Composable
fun AuthScreen(
    initialIsLogin: Boolean,
    onNavigateToSignUp: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    authViewModel: AuthViewModel,
    isConnected: Boolean = true
) {
    val view = LocalView.current
    val authState by authViewModel.authState.collectAsStateWithLifecycle()

    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    var nameError by remember { mutableStateOf(false) }
    var emailError by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf(false) }
    var confirmPasswordError by remember { mutableStateOf(false) }
    var otpError by remember { mutableStateOf(false) }
    var newPasswordError by remember { mutableStateOf(false) }

    var isVerifyingEmail by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var timerSeconds by remember { mutableIntStateOf(60) }
    var isTimerRunning by remember { mutableStateOf(false) }

    var currentStep by remember(initialIsLogin) {
        mutableStateOf(if (initialIsLogin) ScreenStep.LOGIN else ScreenStep.SIGNUP)
    }

    val isSubFlow = currentStep != ScreenStep.LOGIN && currentStep != ScreenStep.SIGNUP
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val meshBrush = remember(isDark) {
        Brush.verticalGradient(
            listOf(BrandPurple.copy(alpha = if (isDark) 0.12f else 0.05f), Color.Transparent)
        )
    }

    BackHandler(enabled = isSubFlow) {
        errorMessage = null
        authViewModel.clearError()
        authViewModel.resetAuthState()
        currentStep = if (initialIsLogin) ScreenStep.LOGIN else ScreenStep.SIGNUP
    }

    LaunchedEffect(isTimerRunning, timerSeconds) {
        if (isTimerRunning && timerSeconds > 0) {
            delay(1000L.milliseconds)
            timerSeconds--
        } else if (timerSeconds == 0) {
            isTimerRunning = false
        }
    }

    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.LoggedIn -> {
                errorMessage = null
                successMessage = null
            }
            is AuthState.OtpVerificationRequired -> {
                errorMessage = null
                successMessage = null
                currentStep = ScreenStep.VERIFY_REGISTRATION_OTP
                timerSeconds = 60
                isTimerRunning = true
            }
            is AuthState.PasswordResetRequired -> {
                errorMessage = null
                successMessage = null
                currentStep = ScreenStep.VERIFY_RESET_OTP
                timerSeconds = 60
                isTimerRunning = true
            }
            is AuthState.SuccessMessage -> {
                successMessage = (authState as AuthState.SuccessMessage).message
                errorMessage = null
                otpCode = ""
                newPassword = ""
                // Automatically navigate back to Login/Signup start
                currentStep = if (initialIsLogin) ScreenStep.LOGIN else ScreenStep.SIGNUP
            }
            is AuthState.Error -> {
                errorMessage = (authState as AuthState.Error).message
                successMessage = null
            }
            is AuthState.LoggedOut -> {
                errorMessage = null
                successMessage = null
            }
            else -> {
                errorMessage = null
                successMessage = null
            }
        }
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
        }
    }

    fun validateAndProceed() {
        emailError = false; passwordError = false; otpError = false; newPasswordError = false; nameError = false; confirmPasswordError = false
        when (currentStep) {
            ScreenStep.LOGIN -> {
                if (email.isBlank() || password.isBlank()) {
                    emailError = email.isBlank(); passwordError = password.isBlank()
                    authViewModel.showLocalValidationError("Please fill in all fields.")
                } else {
                    authViewModel.signInWithEmail(email, password)
                }
            }
            ScreenStep.SIGNUP -> {
                if (email.isBlank() || password.isBlank() || fullName.isBlank() || confirmPassword.isBlank()) {
                    emailError = email.isBlank(); passwordError = password.isBlank(); nameError = fullName.isBlank(); confirmPasswordError = confirmPassword.isBlank()
                    authViewModel.showLocalValidationError("Please fill in all fields.")
                } else if (password != confirmPassword) {
                    confirmPasswordError = true
                    authViewModel.showLocalValidationError("Passwords do not match.")
                } else if (emailError) {
                    authViewModel.showLocalValidationError("Please provide a valid, existing email.")
                } else {
                    authViewModel.signUpWithEmail(email, password, confirmPassword, fullName)
                }
            }
            ScreenStep.FORGOT_PASSWORD_REQUEST -> {
                if (email.isBlank()) {
                    emailError = true
                    authViewModel.showLocalValidationError("Enter your email to reset.")
                } else authViewModel.requestPasswordReset(email)
            }
            ScreenStep.VERIFY_REGISTRATION_OTP, ScreenStep.VERIFY_RESET_OTP -> {
                if (otpCode.length < 6 || (currentStep == ScreenStep.VERIFY_RESET_OTP && newPassword.isBlank())) {
                    otpError = otpCode.length < 6
                    newPasswordError = currentStep == ScreenStep.VERIFY_RESET_OTP && newPassword.isBlank()
                    authViewModel.showLocalValidationError("Invalid entry. Please check fields.")
                } else {
                    authViewModel.submitOtp(otpCode, newPassword)
                }
            }
        }
    }

    fun handleResendOtp() {
        otpCode = ""
        timerSeconds = 60
        isTimerRunning = true
        if (currentStep == ScreenStep.VERIFY_REGISTRATION_OTP) {
            authViewModel.resendRegistrationOtp(email)
        } else {
            authViewModel.requestPasswordReset(email)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .background(meshBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Spacer(Modifier.height(40.dp))
            BrandLogoSection()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Spacer(Modifier.height(24.dp))
                AuthHeaderSection(currentStep)

                Spacer(Modifier.height(32.dp))
                ErrorDisplaySection(errorMessage) { authViewModel.clearError() }
                SuccessDisplaySection(successMessage) { authViewModel.clearError() }

                AnimatedContent(
                    targetState = currentStep,
                    transitionSpec = { (fadeIn() + slideInHorizontally { it }).togetherWith(fadeOut() + slideOutHorizontally { -it }) },
                    label = "AuthFormSwitcher"
                ) { step ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        when (step) {
                            ScreenStep.LOGIN, ScreenStep.SIGNUP -> {
                                val isLogin = step == ScreenStep.LOGIN
                                StandardAuthForm(
                                    fullName = fullName,
                                    email = email,
                                    password = password,
                                    confirmPassword = confirmPassword,
                                    isLogin = isLogin,
                                    nameError = nameError,
                                    emailError = emailError,
                                    passwordError = passwordError,
                                    confirmPasswordError = confirmPasswordError,
                                    isVerifyingEmail = isVerifyingEmail,
                                    isDark = isDark,
                                    onNameChange = { fullName = it; nameError = false },
                                    onEmailChange = { email = it; emailError = false },
                                    onEmailFocusChange = { hasFocus ->
                                        if (step == ScreenStep.SIGNUP && !hasFocus && email.isNotBlank()) {
                                            scope.launch {
                                                isVerifyingEmail = true
                                                val isValid = authViewModel.verifyEmailLive(email)
                                                emailError = !isValid
                                                isVerifyingEmail = false
                                                if (!isValid) {
                                                    authViewModel.showLocalValidationError("This email address is invalid or does not exist.")
                                                }
                                            }
                                        }
                                    },
                                    onPasswordChange = { password = it; passwordError = false },
                                    onConfirmPasswordChange = { confirmPassword = it; confirmPasswordError = false },
                                    onForgotClick = {
                                        errorMessage = null
                                        authViewModel.clearError()
                                        currentStep = ScreenStep.FORGOT_PASSWORD_REQUEST
                                    }
                                )

                                Spacer(Modifier.height(24.dp))

                                AuthPrimaryButton(
                                    text = if(isLogin) "Sign In" else "Create Account",
                                    isLoading = authState is AuthState.Loading
                                ) { validateAndProceed() }

                                Spacer(Modifier.height(24.dp))
                                OrDivider(isDark)
                                Spacer(Modifier.height(24.dp))

                                GoogleSignInButton(isLoading = authState is AuthState.Loading, isDark = isDark) {
                                    onGoogleSignInClick()
                                }
                            }
                            ScreenStep.FORGOT_PASSWORD_REQUEST -> {
                                AuthInput(email, { email = it; emailError = false }, "Account Email", Icons.Default.Email, isError = emailError, keyboardType = KeyboardType.Email, isDark = isDark)
                                Spacer(Modifier.height(24.dp))
                                AuthPrimaryButton("Send Code", authState is AuthState.Loading) { validateAndProceed() }
                            }
                            ScreenStep.VERIFY_REGISTRATION_OTP -> {
                                AuthInput(otpCode, { if (it.length <= 6) { otpCode = it; otpError = false } }, "Verification Code", Icons.Default.Pin, isError = otpError, keyboardType = KeyboardType.Number, isDark = isDark)
                                Spacer(Modifier.height(16.dp))
                                ResendOtpSection(timerSeconds, isTimerRunning) { handleResendOtp() }
                                Spacer(Modifier.height(24.dp))
                                AuthPrimaryButton("Verify Email", authState is AuthState.Loading) { validateAndProceed() }
                            }
                            ScreenStep.VERIFY_RESET_OTP -> {
                                AuthInput(otpCode, { if (it.length <= 6) { otpCode = it; otpError = false } }, "OTP from Email", Icons.Default.Pin, isError = otpError, keyboardType = KeyboardType.Number, isDark = isDark)
                                Spacer(Modifier.height(16.dp))
                                AuthInput(newPassword, { newPassword = it; newPasswordError = false }, "New Password", Icons.Default.Lock, isError = newPasswordError, isPassword = true, isDark = isDark)
                                PasswordStrengthMeter(newPassword)
                                Spacer(Modifier.height(16.dp))
                                ResendOtpSection(timerSeconds, isTimerRunning) { handleResendOtp() }
                                Spacer(Modifier.height(24.dp))
                                AuthPrimaryButton("Reset Password", authState is AuthState.Loading) { validateAndProceed() }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            if (currentStep == ScreenStep.LOGIN || currentStep == ScreenStep.SIGNUP) {
                AuthSwitchText(if (currentStep == ScreenStep.LOGIN) "New here? Create an Account" else "Already a member? Log In") {
                    errorMessage = null
                    authViewModel.clearError()
                    authViewModel.resetAuthState()
                    if (currentStep == ScreenStep.LOGIN) {
                        currentStep = ScreenStep.SIGNUP
                        onNavigateToSignUp()
                    } else {
                        currentStep = ScreenStep.LOGIN
                        onNavigateToLogin()
                    }
                }
            } else {
                AuthSwitchText("Cancel and Go Back", isCancel = true) {
                    errorMessage = null
                    authViewModel.clearError()
                    authViewModel.resetAuthState()
                    currentStep = if (initialIsLogin) ScreenStep.LOGIN else ScreenStep.SIGNUP
                }
            }

            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
fun PasswordStrengthMeter(password: String) {
    if (password.isEmpty()) return
    val appColors = LocalAppColors.current
    val strength = remember(password) {
        var score = 0
        if (password.length > 6) score++
        if (password.any { it.isUpperCase() }) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++
        score
    }
    val color = when (strength) {
        0, 1 -> appColors.trendRed
        2 -> appColors.trendOrange
        3 -> appColors.trendGreen.copy(alpha = 0.8f)
        else -> appColors.trendGreen
    }
    val label = when (strength) {
        0, 1 -> "Weak"
        2 -> "Fair"
        3 -> "Good"
        else -> "Strong"
    }
    Column(modifier = Modifier.padding(top = 8.dp).fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Security", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { index ->
                Box(modifier = Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (index < strength) color else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)))
            }
        }
    }
}

@Composable
fun StandardAuthForm(
    fullName: String, email: String, password: String, confirmPassword: String, isLogin: Boolean,
    nameError: Boolean, emailError: Boolean, passwordError: Boolean, confirmPasswordError: Boolean,
    isVerifyingEmail: Boolean, isDark: Boolean,
    onNameChange: (String) -> Unit, onEmailChange: (String) -> Unit, onEmailFocusChange: (Boolean) -> Unit,
    onPasswordChange: (String) -> Unit, onConfirmPasswordChange: (String) -> Unit, onForgotClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!isLogin) {
            AuthInput(fullName, onNameChange, "Full Name", Icons.Default.Person, isError = nameError, isDark = isDark)
            Spacer(Modifier.height(16.dp))
        }

        AuthInput(
            value = email, 
            onValueChange = onEmailChange, 
            label = if (isVerifyingEmail) "Verifying Email..." else "Email", 
            icon = Icons.Default.Email, 
            modifier = Modifier.onFocusChanged { onEmailFocusChange(it.isFocused) },
            isError = emailError, 
            keyboardType = KeyboardType.Email, 
            isDark = isDark
        )
        Spacer(Modifier.height(16.dp))
        AuthInput(password, onPasswordChange, "Password", Icons.Default.Lock, isError = passwordError, isPassword = true, isDark = isDark)

        if (!isLogin) {
            Spacer(Modifier.height(16.dp))
            AuthInput(confirmPassword, onConfirmPasswordChange, "Confirm Password", Icons.Default.Lock, isError = confirmPasswordError, isPassword = true, isDark = isDark)
            PasswordStrengthMeter(password)
        }
        else {
            TextButton(onClick = onForgotClick, modifier = Modifier.align(Alignment.End)) {
                Text("Forgot Password?", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = BrandPurple)
            }
        }
    }
}

@Composable
fun ErrorDisplaySection(message: String?, onTimeout: () -> Unit) {
    val appColors = LocalAppColors.current
    LaunchedEffect(message) {
        if (message != null) {
            delay(5000L.milliseconds)
            onTimeout()
        }
    }
    AnimatedVisibility(visible = message != null, enter = expandVertically(), exit = shrinkVertically()) {
        Box(
            modifier = Modifier
                .padding(bottom = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(appColors.trendRed.copy(alpha = 0.1f))
                .border(1.dp, appColors.trendRed.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, null, tint = appColors.trendRed, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(message ?: "", color = appColors.trendRed, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SuccessDisplaySection(message: String?, onTimeout: () -> Unit) {
    val appColors = LocalAppColors.current
    LaunchedEffect(message) {
        if (message != null) {
            delay(5000L.milliseconds)
            onTimeout()
        }
    }
    AnimatedVisibility(visible = message != null, enter = expandVertically(), exit = shrinkVertically()) {
        Box(
            modifier = Modifier
                .padding(bottom = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(appColors.trendGreen.copy(alpha = 0.1f))
                .border(1.dp, appColors.trendGreen.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = appColors.trendGreen, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(message ?: "", color = appColors.trendGreen, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AuthPrimaryButton(text: String, isLoading: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        enabled = !isLoading,
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 6.dp,
            pressedElevation = 2.dp,
            disabledElevation = 0.dp
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = BrandPurple,
            contentColor = Color.White,
            disabledContainerColor = BrandPurple.copy(alpha = 0.8f),
            disabledContentColor = Color.White.copy(alpha = 0.8f)
        )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.size(24.dp),
                strokeWidth = 3.dp
            )
        } else {
            Text(text, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
fun GoogleSignInButton(isLoading: Boolean, isDark: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .border(
                width = 1.dp,
                color = if (isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.1f),
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White,
            contentColor = if (isDark) Color.White else Color.Black,
            disabledContentColor = (if (isDark) Color.White else Color.Black).copy(alpha = 0.6f)
        ),
        enabled = !isLoading
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = BrandPurple,
                modifier = Modifier.size(24.dp),
                strokeWidth = 3.dp
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_google_logo),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text("Continue with Google", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
fun ResendOtpSection(timerSeconds: Int, isTimerRunning: Boolean, onResendClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(text = "Didn't receive the code? ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (isTimerRunning) Text(text = "Resend in ${timerSeconds}s", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = BrandPurple)
        else {
            TextButton(onClick = onResendClick, contentPadding = PaddingValues(0.dp)) {
                Text(text = "Resend OTP", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = BrandPurple)
            }
        }
    }
}

@Composable
fun BrandLogoSection() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .shadow(24.dp, CircleShape, spotColor = BrandPurple.copy(alpha = 0.6f))
                .background(Brush.linearGradient(listOf(BrandPurple, Color(0xFF9575CD))), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.TrendingUp, null, modifier = Modifier.size(38.dp), tint = Color.White)
        }
        Spacer(Modifier.height(16.dp))
        Text("APEX INVEST", fontWeight = FontWeight.Black, letterSpacing = 6.sp, style = MaterialTheme.typography.titleMedium, color = BrandPurple)
    }
}

@Composable
fun AuthHeaderSection(step: ScreenStep) {
    val (title, subtitle) = when (step) {
        ScreenStep.LOGIN -> "Welcome Back" to "Sign in to manage your portfolio"
        ScreenStep.SIGNUP -> "Join ApexInvest" to "Start your investment journey"
        ScreenStep.FORGOT_PASSWORD_REQUEST -> "Reset Password" to "Enter email to receive a code"
        ScreenStep.VERIFY_REGISTRATION_OTP -> "Verify Email" to "Enter the code sent to your inbox"
        ScreenStep.VERIFY_RESET_OTP -> "New Password" to "Secure your account"
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = BrandPurple, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun OrDivider(isDark: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if(isDark) 0.15f else 0.2f))
        Text("OR", modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if(isDark) 0.15f else 0.2f))
    }
}

@Composable
fun AuthSwitchText(text: String, isCancel: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(text, fontWeight = if (isCancel) FontWeight.Medium else FontWeight.Bold, color = if (isCancel) MaterialTheme.colorScheme.onSurfaceVariant else BrandPurple)
    }
}

@Composable
fun AuthInput(
    value: String, 
    onValueChange: (String) -> Unit, 
    label: String, 
    icon: ImageVector,
    modifier: Modifier = Modifier,
    isError: Boolean = false, 
    isPassword: Boolean = false, 
    keyboardType: KeyboardType = KeyboardType.Text, 
    isDark: Boolean
) {
    val appColors = LocalAppColors.current

    @Suppress("DEPRECATION")
    val visualTransformation = remember(isPassword) {
        if (isPassword) PasswordVisualTransformation() else VisualTransformation.None
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, modifier = Modifier.size(20.dp)) },
        isError = isError,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = if (isDark) Color.White else Color.Black,
            unfocusedTextColor = if (isDark) Color.White else Color.Black,
            focusedContainerColor = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.05f),
            unfocusedContainerColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.Transparent,
            errorContainerColor = appColors.trendRed.copy(alpha = 0.05f),
            focusedBorderColor = BrandPurple,
            unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.12f),
            errorBorderColor = appColors.trendRed,
            focusedLeadingIconColor = BrandPurple,
            unfocusedLeadingIconColor = if (isDark) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.4f),
            focusedLabelColor = BrandPurple,
            unfocusedLabelColor = if (isDark) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.4f)
        )
    )
}
