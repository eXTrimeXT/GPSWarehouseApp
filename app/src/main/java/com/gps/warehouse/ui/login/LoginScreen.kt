package com.gps.warehouse.ui.login

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gps.warehouse.ui.MainViewModel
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.gps.warehouse.ui.components.AppIconCow
import kotlinx.coroutines.delay

// ==================== WRAPPER: Связь с ViewModel ====================
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    viewModel: MainViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current

    // Локальное состояние для UI, вычисленное из ViewModel
    val isLoading = uiState is MainViewModel.UiState.Loading
    val errorMessage = (uiState as? MainViewModel.UiState.Error)?.message

    // Отслеживаем успешный вход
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
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var currentEnv by rememberSaveable { mutableStateOf(Constants.currentEnvironment) }

    // === ПАСХАЛКА ===
    var clickCount by rememberSaveable { mutableIntStateOf(0) }
    var showCowIcon by rememberSaveable { mutableStateOf(false) }

    // Сбрасываем счетчик кликов при смене вкладки среды
    LaunchedEffect(currentEnv) {
        clickCount = 0
    }
    // === Конец пасхалки ===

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
        initialValue = 1f,
        targetValue = 1.04f,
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
                    // значение @ время (мс)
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
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
    ) {
        // Декоративные круги (radial gradient, alpha)
        Box(
            modifier = Modifier
                .size(260.dp)
                .offset(x = (-60).dp, y = (-40).dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0f)
                        )
                    ),
                    shape = CircleShape
                )
        )
        Box(
            modifier = Modifier
                .size(220.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 50.dp, y = 40.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0f)
                        )
                    ),
                    shape = CircleShape
                )
        )

        // === Контент ===
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {

            // ===== ЛОГОТИП + ЗАГОЛОВОК =====
//            AnimatedVisibility(
//                visible = showLogo,
//                enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { -it / 4 }
//            ) {
//                Column(horizontalAlignment = Alignment.CenterHorizontally) {
//                    Surface(
//                        shape = CircleShape,
//                        color = MaterialTheme.colorScheme.surface,
//                        shadowElevation = 12.dp,
//                        tonalElevation = 2.dp,
//                        modifier = Modifier
//                            .size(140.dp)
//                            .graphicsLayer { scaleX = pulseScale; scaleY = pulseScale }
//                            .clip(CircleShape)
//                            .clickable { // Обработка кликов
//                                if (currentEnv == Constants.Environment.TEST) {
//                                    clickCount++
//                                    if (clickCount >= 5) {
//                                        showCowIcon = !showCowIcon // Переключаем состояние
//                                        clickCount = 0 // Сбрасываем счетчик
//                                    }
//                                }
//                            }
//                    ) {
//                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
//                            // Логика отображения пасхалки
//                            if (showCowIcon && currentEnv == Constants.Environment.TEST) {
//                                AppIconCow(modifier = Modifier.fillMaxSize())
//                            } else {
//                                if (isProd) AppIconProd() else AppIconTest()
//                            }
//                        }
//                    }
//
//                    Spacer(Modifier.height(14.dp))
//
//                    Text(
//                        text = "Авторизация",
//                        style = MaterialTheme.typography.headlineSmall,
//                        fontWeight = FontWeight.Bold,
//                        letterSpacing = 0.5.sp,
//                        color = MaterialTheme.colorScheme.onSurface
//                    )
//                    Text(
//                        text = "GPS RS · Складской учёт",
//                        style = MaterialTheme.typography.bodyMedium,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant
//                    )
//                }
//            }


            // ===== ЛОГОТИП + ЗАГОЛОВОК =====
            AnimatedVisibility(
                visible = showLogo,
                enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { -it / 4 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {

                    // Используем Crossfade для плавной замены круга на корову
                    Crossfade(
                        targetState = showCowIcon && currentEnv == Constants.Environment.TEST,
                        animationSpec = tween(400),
                        label = "IconSwitch"
                    ) { isCow ->
                        if (isCow) {
                            // --- ПАСХАЛКА: Корова ---
                            // Увеличиваем ширину, чтобы корова влезла целиком, не обрезаясь
                            Box(
                                modifier = Modifier
                                    .width(850.dp)
                                    .height(240.dp)
                                    .clickable { // Клик по корове, чтобы убрать её (или можно убрать клик, если нужно только 5 раз)
                                        if (currentEnv == Constants.Environment.TEST) {
                                            clickCount++
                                            if (clickCount >= 5) {
                                                showCowIcon = false
                                                clickCount = 0
                                            }
                                        }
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
                                    .clickable {
                                        if (currentEnv == Constants.Environment.TEST) {
                                            clickCount++
                                            if (clickCount >= 5) {
                                                showCowIcon = true
                                                clickCount = 0
                                            }
                                        }
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    if (isProd) AppIconProd() else AppIconTest()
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

                    // --- Кастомный переключатель сред ---
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            EnvSegment(
                                text = "ТЕСТ",
                                icon = Icons.Default.BugReport,
                                selected = !isProd,
                                enabled = !isLoading,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    currentEnv = Constants.Environment.TEST
                                    Constants.setEnvironment(Constants.Environment.TEST)
                                    onClearError()
                                }
                            )
                            EnvSegment(
                                text = "ПРОД",
                                icon = Icons.Default.Shield,
                                selected = isProd,
                                enabled = !isLoading,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    currentEnv = Constants.Environment.PROD
                                    Constants.setEnvironment(Constants.Environment.PROD)
                                    onClearError()
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // --- Карточка формы (с тенью и shake) ---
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
                            // Логин
                            OutlinedTextField(
                                value = username,
                                onValueChange = {
                                    username = it
                                    if (errorMessage != null) onClearError()
                                },
                                label = { Text("Логин / Табельный номер") },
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
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { passwordFocus.requestFocus() }
                                )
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
                                    enabled = !isLoading && username.isNotBlank() && password.isNotBlank(),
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
                    Text(
                        text = "API · $apiUrl",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * Кастомный сегмент переключателя среды с плавной анимацией цвета.
 */
@Composable
private fun EnvSegment(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else androidx.compose.ui.graphics.Color.Transparent,
        animationSpec = tween(250),
        label = "envBg"
    )
    val fg by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(250),
        label = "envFg"
    )

    Surface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        shape = RoundedCornerShape(11.dp),
        color = bg,
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                color = fg,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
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