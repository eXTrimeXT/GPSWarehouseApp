//package com.gps.warehouse.ui.login
//
//import androidx.compose.foundation.layout.*
//import androidx.compose.foundation.layout.Arrangement
//import androidx.compose.foundation.rememberScrollState
//import androidx.compose.foundation.text.KeyboardOptions
//import androidx.compose.foundation.verticalScroll
//import androidx.compose.material.icons.Icons
//import androidx.compose.material.icons.filled.Visibility
//import androidx.compose.material.icons.filled.VisibilityOff
//import androidx.compose.material3.*
//import androidx.compose.runtime.*
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.text.input.ImeAction
//import androidx.compose.ui.text.input.KeyboardCapitalization
//import androidx.compose.ui.text.input.KeyboardType
//import androidx.compose.ui.text.input.PasswordVisualTransformation
//import androidx.compose.ui.text.input.VisualTransformation
//import androidx.compose.ui.tooling.preview.Preview
//import androidx.compose.ui.unit.dp
//import com.gps.warehouse.ui.components.ErrorStateView
//import com.gps.warehouse.ui.MainViewModel
//import com.gps.warehouse.ui.components.AppIconProd
//import com.gps.warehouse.ui.components.AppIconTest
//import com.gps.warehouse.ui.components.SplashLoadingScreen
//import com.gps.warehouse.utils.Constants
//
//// Реальный экран
//@Composable
//fun LoginScreen(
//    onLoginSuccess: () -> Unit,
//    viewModel: MainViewModel
//) {
//    val uiState by viewModel.uiState.collectAsState()
//
//    var username by remember { mutableStateOf("") }
//    var password by remember { mutableStateOf("") }
//
//    LaunchedEffect(uiState) {
//        if (uiState is MainViewModel.UiState.LoggedIn) {
//            onLoginSuccess()
//        }
//    }
//
//    // Если состояние Loading И поля пустые (значит это первоначальная проверка токена при старте),
//    // показываем полноэкранный индикатор вместо формы ввода.
//    if (uiState is MainViewModel.UiState.Loading && username.isEmpty() && password.isEmpty()) {
//        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
//            Column(horizontalAlignment = Alignment.CenterHorizontally) {
//                SplashLoadingScreen()
//            }
//        }
//    } else {
//        // Если пользователь уже начал вводить данные, или проверка завершилась ошибкой/успехом,
//        // показываем обычную форму (внутри которой кнопка сама превратится в спиннер при нажатии "Войти")
//        LoginScreenContent(
//            username = username,
//            onUsernameChange = { username = it },
//            password = password,
//            onPasswordChange = { password = it },
//            uiState = uiState,
//            onLoginClick = {
//                if (username.isNotBlank() && password.isNotBlank()) {
//                    viewModel.login(username, password)
//                }
//            }
//        )
//    }
//}
//
//// Чистый UI компонент. Принимает только данные и коллбэки
//@Composable
//fun LoginScreenContent(
//    username: String,
//    onUsernameChange: (String) -> Unit,
//    password: String,
//    onPasswordChange: (String) -> Unit,
//    uiState: MainViewModel.UiState,
//    onLoginClick: () -> Unit
//) {
//    // Состояние для переключения видимости пароля
//    var isPasswordVisible by remember { mutableStateOf(false) }
//
//    Column(
//        modifier = Modifier
//            .fillMaxSize()
////            .padding(8.dp)
//            .verticalScroll(rememberScrollState()),
//        horizontalAlignment = Alignment.CenterHorizontally,
//        verticalArrangement = Arrangement.Top
//    ) {
//        Text(text = "Авторизация GPS RS", style = MaterialTheme.typography.headlineMedium)
//        Spacer(modifier = Modifier.height(12.dp))
//
//        if (Constants.BASE_URL_API.contains("gps-rs")) {
//            AppIconProd()
//        } else {
//            AppIconTest()
//        }
//
//        OutlinedTextField(
//            value = username,
//            onValueChange = onUsernameChange,
//            label = { Text("Логин") },
//            modifier = Modifier.fillMaxWidth().padding(4.dp),
//            enabled = uiState !is MainViewModel.UiState.Loading
//        )
//        Spacer(modifier = Modifier.height(8.dp))
//
//        OutlinedTextField(
//            value = password,
//            onValueChange = onPasswordChange,
//            label = { Text("Пароль") },
//            modifier = Modifier.fillMaxWidth().padding(4.dp),
//
//            // Если пароль виден - показываем текст, иначе скрываем
//            visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
//
//            // Запрет на сохранение в словарь и автокоррекцию
//            keyboardOptions = KeyboardOptions(
//                capitalization = KeyboardCapitalization.Unspecified,
//                autoCorrectEnabled = false,
//                keyboardType = KeyboardType.Password,
//                imeAction = ImeAction.Unspecified,
//                platformImeOptions = null,
//                showKeyboardOnFocus = null, hintLocales = null
//            ),
//
//            // Иконка глаза справа
//            trailingIcon = {
//                val image = if (isPasswordVisible) Icons.Filled.Visibility
//                else Icons.Filled.VisibilityOff
//
//                IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
//                    Icon(
//                        imageVector = image,
//                        contentDescription = if (isPasswordVisible) "Скрыть пароль" else "Показать пароль"
//                    )
//                }
//            },
//            enabled = uiState !is MainViewModel.UiState.Loading
//        )
//        Spacer(modifier = Modifier.height(16.dp))
//
//        Button(
//            onClick = onLoginClick,
//            enabled = uiState !is MainViewModel.UiState.Loading,
//            modifier = Modifier.fillMaxWidth().padding(4.dp)
//        ) {
//            if (uiState is MainViewModel.UiState.Loading) {
//                // Для кнопок лучше оставить CircularProgressIndicator, а не SplashLoadingScreen
//                CircularProgressIndicator(
//                    color = MaterialTheme.colorScheme.onPrimary,
//                    modifier = Modifier.size(24.dp)
//                )
//            } else {
//                Text("Войти")
//            }
//        }
//
//        if (uiState is MainViewModel.UiState.Loading) {
//            SplashLoadingScreen()
//        }
//
//        if (uiState is MainViewModel.UiState.Error) {
//            ErrorStateView(
//                message = uiState.message
//            )
//        }
//    }
//}
//
//@Preview(showBackground = true, name = "Login - Default")
//@Composable
//fun LoginScreenPreviewDefault() {
//    LoginScreenContent(
//        username = "",
//        onUsernameChange = {},
//        password = "",
//        onPasswordChange = {},
//        uiState = MainViewModel.UiState.Idle,
//        onLoginClick = {}
//    )
//}
//
//@Preview(showBackground = true)
//@Composable
//fun LoginScreenPreviewError() {
//    LoginScreenContent(
//        username = "",
//        onUsernameChange = {},
//        password = "",
//        onPasswordChange = {},
//        uiState = MainViewModel.UiState.Error("Error"),
//        onLoginClick = {}
//    )
//}



package com.gps.warehouse.ui.login

import android.annotation.SuppressLint
import android.util.Log
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gps.warehouse.ui.MainViewModel
import com.gps.warehouse.ui.components.AppIconProd
import com.gps.warehouse.ui.components.AppIconTest
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.utils.Constants
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    viewModel: MainViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    // Состояние пейджера (0 = TEST, 1 = PROD)
    val initialPage = if (Constants.currentEnvironment == Constants.Environment.PROD) 1 else 0
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = {2} )

    // Отслеживаем успешный вход
    LaunchedEffect(uiState, pagerState.currentPage) {
        if (uiState is MainViewModel.UiState.LoggedIn) {
            onLoginSuccess()
        }
        // Синхронизируем свайп с текущим окружением в Constants
        if (pagerState.currentPage == 0) {
            Constants.setEnvironment(Constants.Environment.TEST)
            Log.w("LoginScreen", "page = 1, TEST")
        } else if (pagerState.currentPage == 1) {
            Constants.setEnvironment(Constants.Environment.PROD)
            Log.w("LoginScreen", "page = 2, PROD")
        }
    }

    // Если идет первоначальная проверка токена и поля пустые, показываем Splash
    if (uiState is MainViewModel.UiState.Loading) {
        // Но если пользователь уже начал что-то делать или есть ошибка, не блокируем экран
        // (Эту логику можно упростить, если MainViewModel сам не кидает Loading при старте без нужды)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Заголовок и переключатель сред
        Text(
            text = "Авторизация в GPS-RS",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Табы для визуального переключения (синхронизированы со свайпом)
        TabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            Tab(
                selected = pagerState.currentPage == 0,
                onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(0) }
                    Constants.setEnvironment(Constants.Environment.TEST)
                },
                text = { Text("ТЕСТ", fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = pagerState.currentPage == 1,
                onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(1) }
                    Constants.setEnvironment(Constants.Environment.PROD)
                },
                text = { Text("ПРОД", fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Свайпаемая область с формами
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            val isTest = page == 0
            LoginCardContent(
                isTestEnv = isTest,
                uiState = uiState,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun LoginCardContent(
    isTestEnv: Boolean,
    uiState: MainViewModel.UiState,
    viewModel: MainViewModel = hiltViewModel()
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Иконка приложения в зависимости от среды
            if (isTestEnv) {
                AppIconTest()
                Spacer(modifier = Modifier.height(8.dp))
                AssistChip(
                    onClick = { },
                    label = { Text("Тестовый стенд", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.BugReport, null, Modifier.size(16.dp)) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        labelColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                )
            } else {
                AppIconProd()
                Spacer(modifier = Modifier.height(8.dp))
                AssistChip(
                    onClick = { },
                    label = { Text("Продуктивная среда", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.Shield, null, Modifier.size(16.dp)) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Логин / Табельный номер") },
                leadingIcon = { Icon(Icons.Default.Person, "Логин") },
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState !is MainViewModel.UiState.Loading,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Unspecified,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Пароль") },
                leadingIcon = { Icon(Icons.Default.Lock, "Пароль") },
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState !is MainViewModel.UiState.Loading,
                singleLine = true,
                visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                trailingIcon = {
                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                        Icon(
                            imageVector = if (isPasswordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = if (isPasswordVisible) "Скрыть пароль" else "Показать пароль"
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Кнопка входа с интегрированным индикатором загрузки
            Button(
                onClick = {
                    if (username.isNotBlank() && password.isNotBlank()) {
                        viewModel.login(username.trim(), password)
                    }
                },
                enabled = uiState !is MainViewModel.UiState.Loading && username.isNotBlank() && password.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                if (uiState is MainViewModel.UiState.Loading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 3.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Вход...", fontWeight = FontWeight.Bold)
                } else {
                    Text("Войти в систему", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }

            // Отображение ошибок
            if (uiState is MainViewModel.UiState.Error) {
                Spacer(modifier = Modifier.height(16.dp))
                ErrorStateView(
                    message = uiState.message,
                    onRetry = { /* Можно добавить кнопку повтора, если нужно */ }
                )
            }
        }
    }
}

// ================= PREVIEWS =================

@SuppressLint("ViewModelConstructorInComposable")
@Preview(showBackground = true, name = "Login - Test Env")
@Composable
fun LoginScreenPreviewTest() {
    MaterialTheme {
        Surface {
            LoginCardContent(
                isTestEnv = true,
                uiState = MainViewModel.UiState.Idle,
            )
        }
    }
}

@SuppressLint("ViewModelConstructorInComposable")
@Preview(showBackground = true, name = "Login - Prod Env with Error")
@Composable
fun LoginScreenPreviewProdError() {
    MaterialTheme {
        Surface {
            LoginCardContent(
                isTestEnv = false,
                uiState = MainViewModel.UiState.Error("Неверный логин или пароль"),
            )
        }
    }
}