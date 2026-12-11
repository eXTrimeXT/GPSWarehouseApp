package com.gps.warehouse.ui.themes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive

@Composable
fun NewYearThemeWrapper(
    isEnabled: Boolean,
    isDarkTheme: Boolean, // <-- Добавлено для адаптации цветов
    content: @Composable () -> Unit
) {
    if (!isEnabled) {
        content()
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        content() // Основной контент приложения

        // Анимация падающего снега с учетом темы
        FallingSnow(
            modifier = Modifier.fillMaxSize(),
            isDarkTheme = isDarkTheme
        )
    }
}

@Composable
private fun FallingSnow(modifier: Modifier = Modifier, isDarkTheme: Boolean) {
    // Инициализируем снежинки один раз при создании
    val snowflakes = remember {
        List(45) { // Чуть увеличили количество для красоты (45 частиц все еще очень легковесно)
            Snowflake(
                x = Random.nextFloat(),
                y = Random.nextFloat() * 1000f,
                size = Random.nextFloat() * 4f + 2f,
                speed = Random.nextFloat() * 2f + 1f,
                opacity = Random.nextFloat() * 0.5f + 0.3f
            )
        }
    }

    var frame by remember { mutableIntStateOf(0) }
    var screenWidth by remember { mutableFloatStateOf(1f) }
    var screenHeight by remember { mutableFloatStateOf(1f) }

    // Адаптация цвета снега под тему
    val snowColor = if (isDarkTheme) {
        Color.White // На темном фоне белый снег выглядит идеально
    } else {
        // На светлом фоне используем "ледяной" оттенок с высокой непрозрачностью,
        // чтобы он был виден, но оставался праздничным
        Color(0xFFE3F2FD)
    }

    Canvas(modifier = modifier) {
        screenWidth = size.width
        screenHeight = size.height

        // Чтение переменной 'frame' подписывает Canvas на изменения
        val currentFrame = frame

        snowflakes.forEach { flake ->
            drawCircle(
                color = snowColor.copy(alpha = flake.opacity),
                radius = flake.size,
                center = Offset(flake.x * screenWidth, flake.y)
            )
        }
    }

    // Цикл анимации, синхронизированный с частотой обновления экрана (VSync)
    LaunchedEffect(Unit) {
        var lastFrameTime = 0L

        while (isActive) {
            // withFrameNanos гарантирует плавность и синхронизацию с дисплеем (60fps+)
            withFrameNanos { frameTimeNanos ->
                if (lastFrameTime == 0L) {
                    lastFrameTime = frameTimeNanos
                }

                // Вычисляем время, прошедшее с последнего кадра (в миллисекундах)
                val deltaTime = (frameTimeNanos - lastFrameTime) / 1_000_000f
                lastFrameTime = frameTimeNanos

                snowflakes.forEach { flake ->
                    // Используем deltaTime, чтобы скорость падения не зависела от FPS устройства
                    // Делим на 16f, так как 16мс — это базовая длительность кадра при 60 FPS
                    val speedMultiplier = deltaTime / 16f

                    flake.y += flake.speed * speedMultiplier
                    flake.x += (Random.nextFloat() - 0.5f) * 0.015f * speedMultiplier // Ветер

                    // Если снежинка улетела вниз, возвращаем её наверх
                    if (screenHeight > 0 && flake.y > screenHeight) {
                        flake.y = -10f
                        flake.x = Random.nextFloat()
                        flake.speed = Random.nextFloat() * 2f + 1f
                        flake.size = Random.nextFloat() * 4f + 2f
                        // Для светлой темы делаем снег чуть более заметным при респауне
                        flake.opacity = if (isDarkTheme) {
                            Random.nextFloat() * 0.5f + 0.3f
                        } else {
                            Random.nextFloat() * 0.4f + 0.6f // Минимум 0.6 непрозрачности
                        }
                    }

                    flake.x = flake.x.coerceIn(0f, 1f)
                }

                // Триггер перерисовки
                frame++
            }
        }
    }
}

private class Snowflake(
    var x: Float,
    var y: Float,
    var size: Float,
    var speed: Float,
    var opacity: Float
)