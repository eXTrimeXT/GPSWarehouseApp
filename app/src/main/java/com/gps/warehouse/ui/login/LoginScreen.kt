package com.gps.warehouse.ui.login

import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gps.warehouse.ui.MainViewModel
import com.gps.warehouse.ui.components.AppIconCow
import com.gps.warehouse.ui.components.AppIconProd
import com.gps.warehouse.ui.components.AppIconTest
import com.gps.warehouse.utils.Constants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.gps.warehouse.utils.AppPreferences
import kotlinx.coroutines.delay

// ==================== WRAPPER: Связь с ViewModel ====================
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    viewModel: MainViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current

    val isLoading = uiState is MainViewModel.UiState.Loading
    val errorMessage = (uiState as? MainViewModel.UiState.Error)?.message

    LaunchedEffect(uiState) {
        if (uiState is MainViewModel.UiState.LoggedIn) {
            keyboardController?.hide()
            onLoginSuccess()
        }
    }

    LoginScreenContent(
        isLoading = isLoading,
        errorMessage = errorMessage,
        onLoginClick = { username, password ->
            keyboardController?.hide()
            viewModel.login(username, password)
        },
        onClearError = {
            viewModel.clearGlobalError()
        }
    )
}

// ==================== PURE UI: Компонент для превью ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreenContent(
    isPreview: Boolean = false,
    isLoading: Boolean,
    errorMessage: String?,
    onLoginClick: (String, String) -> Unit,
    onClearError: () -> Unit
) {
    val context = LocalContext.current
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }

    // По умолчанию всегда PROD
    var currentEnv by rememberSaveable {
        mutableStateOf(AppPreferences.getEnvironment(context))
    }

    // === ПАСХАЛКА ===
    var clickCount by rememberSaveable { mutableIntStateOf(0) }
    var showCowIcon by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Инициализация окружения при старте
        Constants.setEnvironment(currentEnv)
    }

    val focusRequester = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val isProd = currentEnv == Constants.Environment.PROD

    // === Staggered появление ===
    var showLogo by remember { mutableStateOf(isPreview) }
    var showForm by remember { mutableStateOf(isPreview) }
    var showFooter by remember { mutableStateOf(isPreview) }
    LaunchedEffect(Unit) {
        showLogo = true
        delay(120); showForm = true
        delay(120); showFooter = true
    }

    // === Пульсация иконки ===
    val infinite = rememberInfiniteTransition(label = "logoPulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 0.95f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    // === Shake при ошибке ===
    val shake = remember { Animatable(0f) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            focusRequester.requestFocus()
            shake.snapTo(0f)
            shake.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 400
                    -12f at 40
                    12f at 90
                    -8f at 140
                    8f at 200
                    -4f at 260
                    4f at 320
                    0f at 400
                }
            )
        }
    }

    // === Press-анимация кнопки ===
    val btnInteraction = remember { MutableInteractionSource() }
    val isPressed by btnInteraction.collectIsPressedAsState()
    val btnScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(120),
        label = "btnScale"
    )

    // === Фон: градиент + декоративные круги ===
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isProd) {
                        // ПРОД: Строгий
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.surface
                        )
                    } else {
                        // ТЕСТ: Мягкий, но отчетливо красный/розовый
                        listOf(
                            androidx.compose.ui.graphics.Color(0xFFF44336).copy(alpha = 0.25f),
                            androidx.compose.ui.graphics.Color(0xFFFFEBEE).copy(alpha = 0.5f),
                            MaterialTheme.colorScheme.surface
                        )
                    }
                )
            )
    ) {
        // Верхний левый круг
        Box(
            modifier = Modifier
                .size(300.dp)
                .offset(x = (-80).dp, y = (-60).dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = if (isProd) {
                            listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), androidx.compose.ui.graphics.Color.Transparent)
                        } else {
                            listOf(androidx.compose.ui.graphics.Color(0xFFE57373).copy(alpha = 0.4f), androidx.compose.ui.graphics.Color.Transparent)
                        }
                    ),
                    shape = CircleShape
                )
        )

        // Нижний правый круг
        Box(
            modifier = Modifier
                .size(260.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 60.dp, y = 50.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = if (isProd) {
                            listOf(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f), androidx.compose.ui.graphics.Color.Transparent)
                        } else {
                            listOf(androidx.compose.ui.graphics.Color(0xFFFF5252).copy(alpha = 0.3f), androidx.compose.ui.graphics.Color.Transparent)
                        }
                    ),
                    shape = CircleShape
                )
        )

        // === Контент ===
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // ===== ЛОГОТИП + ЗАГОЛОВОК =====
            AnimatedVisibility(
                visible = showLogo,
                enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { -it / 4 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Crossfade(
                        targetState = showCowIcon,
                        animationSpec = tween(400),
                        label = "IconSwitch"
                    ) { isCow ->
                        if (isCow) {
                            // --- ПАСХАЛКА: Корова ---
                            Box(
                                modifier = Modifier
                                    .width(850.dp)
                                    .height(240.dp)
                                    // Зависание убирается, если кликнуть по корове (передаем showCowIcon как ключ)
                                    .pointerInput(showCowIcon) {
                                        detectTapGestures(
                                            onTap = { showCowIcon = false },
                                            onLongPress = { showCowIcon = false }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                AppIconCow(modifier = Modifier.fillMaxSize())
                            }
                        } else {
                            // --- ОБЫЧНЫЙ ЛОГОТИП (Круг) ---
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 12.dp,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .size(140.dp)
                                    .graphicsLayer { scaleX = pulseScale; scaleY = pulseScale }
                                    .clip(CircleShape)
                                    // ВАЖНО: передаем isProd и clickCount в ключи, чтобы pointerInput
                                    // видел актуальные значения при каждом клике
                                    .pointerInput(isProd, clickCount) {
                                        detectTapGestures(
                                            onTap = {
                                                clickCount++
                                                if (clickCount >= 1) {
                                                    val newEnv = if (isProd) Constants.Environment.TEST else Constants.Environment.PROD
                                                    currentEnv = newEnv
                                                    Constants.setEnvironment(newEnv)

                                                    // СОХРАНЯЕМ в настройки!
                                                    AppPreferences.setEnvironment(context, newEnv)

                                                    clickCount = 0
                                                    if (newEnv == Constants.Environment.PROD) {
                                                        showCowIcon = false
                                                    }
                                                }
                                            },
                                            onLongPress = {
                                                if (!isProd) {
                                                    showCowIcon = true
                                                }
                                            }
                                        )
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    if (isProd) {
                                        AppIconProd()
                                    } else {
                                        AppIconTest()
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = "Авторизация",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "GPS RS · Складской учёт",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // ===== ФОРМА =====
            AnimatedVisibility(
                visible = showForm,
                enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 4 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {

                    // Карточка формы (с тенью и shake)
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { translationX = shake.value }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val isUsernameValid = username.isBlank() || username.startsWith("gw", ignoreCase = true)
                            // Логин
                            OutlinedTextField(
                                value = username,
                                onValueChange = {
                                    username = it
                                    if (errorMessage != null) onClearError()
                                },
                                label = { Text("Логин") },
                                leadingIcon = { Icon(Icons.Default.Person, null) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                                enabled = !isLoading,
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    cursorColor = MaterialTheme.colorScheme.primary,
                                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    // Перекрашиваем рамку в красный, если ошибка
                                    errorBorderColor = MaterialTheme.colorScheme.error,
                                    errorLabelColor = MaterialTheme.colorScheme.error,
                                    errorLeadingIconColor = MaterialTheme.colorScheme.error
                                ),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { passwordFocus.requestFocus() }
                                ),

                                // Проверка на правильность ввода логина
                                isError = !isUsernameValid,
                                supportingText = {
                                    if (!isUsernameValid) {
                                        Text(
                                            text = "Логин должен начинаться с 'gw'",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                },
                            )

                            // Пароль
                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    if (errorMessage != null) onClearError()
                                },
                                label = { Text("Пароль") },
                                leadingIcon = { Icon(Icons.Default.Lock, null) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(passwordFocus),
                                enabled = !isLoading,
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    cursorColor = MaterialTheme.colorScheme.primary,
                                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                visualTransformation = if (isPasswordVisible) VisualTransformation.None
                                else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        keyboardController?.hide()
                                        if (username.isNotBlank() && password.isNotBlank()) {
                                            onLoginClick(username.trim(), password)
                                        }
                                    }
                                ),
                                trailingIcon = {
                                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                        Icon(
                                            imageVector = if (isPasswordVisible) Icons.Filled.Visibility
                                            else Icons.Filled.VisibilityOff,
                                            contentDescription = if (isPasswordVisible) "Скрыть пароль"
                                            else "Показать пароль"
                                        )
                                    }
                                }
                            )

                            // Ошибка
                            AnimatedVisibility(
                                visible = errorMessage != null,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Error,
                                            null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
//                                        var errorText = errorMessage.orEmpty()
//                                        if (errorText == "java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.")
//                                            errorText = "Установите правильную дату и время!"

                                        Text(
                                            text = errorMessage.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            // Кнопка с градиентом и press-scale
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { scaleX = btnScale; scaleY = btnScale }
                                    .shadow(
                                        elevation = if (isPressed) 4.dp else 10.dp,
                                        shape = RoundedCornerShape(14.dp),
                                        ambientColor = MaterialTheme.colorScheme.primary,
                                        spotColor = MaterialTheme.colorScheme.primary
                                    )
                                    .background(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                            )
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                            ) {
                                Button(
                                    onClick = {
                                        keyboardController?.hide()
                                        onLoginClick(username.trim(), password)
                                    },
                                    enabled = !isLoading && username.isNotBlank() && password.isNotBlank() && isUsernameValid,
                                    interactionSource = btnInteraction,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        disabledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                        disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)
                                    )
                                ) {
                                    if (isLoading) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text("Вход…", fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Icon(Icons.Default.Login, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Войти в систему",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // ===== ФУТЕР: URL =====
            AnimatedVisibility(
                visible = showFooter,
                enter = fadeIn(tween(500))
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val apiUrl = when (currentEnv) {
                        Constants.Environment.TEST -> Constants.BASE_URL_API_TEST
                        Constants.Environment.PROD -> Constants.BASE_URL_API_PROD
                    }

                    // Добавим легкий визуальный акцент, если мы в тестовой среде
                    val textColor = if (!isProd) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

                    Text(
                        text = "API · $apiUrl",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = textColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )

                    // Версия приложения
                    val info = context.packageManager.getPackageInfo(context.packageName, 0)
                    Text(
                        text = "Version · ${info.versionName}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = textColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth().padding(vertical = 30.dp)
//                            .padding(horizontal = 12.dp, vertical = 18.dp)
                    )
                }
            }
        }
    }
}

// ==================== PREVIEWS ====================

@Preview(showBackground = true, name = "Default State")
@Composable
private fun LoginScreenPreview_Default() {
    MaterialTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            LoginScreenContent(
                isPreview = true,
                isLoading = false,
                errorMessage = null,
                onLoginClick = { _, _ -> },
                onClearError = {}
            )
        }
    }
}

@Preview(showBackground = true, name = "Error State")
@Composable
private fun LoginScreenPreview_Error() {
    MaterialTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            LoginScreenContent(
                isPreview = true,
                isLoading = false,
                errorMessage = "Неверный логин или пароль. Проверьте данные.",
                onLoginClick = { _, _ -> },
                onClearError = {}
            )
        }
    }
}