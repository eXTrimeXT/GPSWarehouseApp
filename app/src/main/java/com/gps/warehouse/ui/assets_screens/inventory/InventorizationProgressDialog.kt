package com.gps.warehouse.ui.assets_screens.inventory

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gps.warehouse.data.remote.assets_dto.DepartmentItemDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskParametersDto
import com.gps.warehouse.data.remote.assets_dto.InventorizationTaskStatusDto
import kotlin.collections.isNotEmpty
import kotlin.collections.map
import kotlin.collections.orEmpty

// ==================== ДИАЛОГ ПРОГРЕССА ====================
@Composable
fun InventorizationProgressDialog(
    taskStatus: InventorizationTaskStatusDto,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSessionClick: ((Int) -> Unit)? = null,
) {
    val isCompleted = taskStatus.status == "completed"
    val isFailed = taskStatus.status == "failed"
    val isProcessing = taskStatus.status == "processing" || taskStatus.status == "pending"

    // Анимация прогресса
    val animatedProgress by animateFloatAsState(
        targetValue = (taskStatus.progressPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500, easing = LinearEasing),
        label = "progress",
    )

    // Цвет прогресса
    val progressColor = when {
        isCompleted -> Color(0xFF2E7D32)   // зелёный
        isFailed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }

    // Даты (YYYY-MM-DD)
    val startDate = taskStatus.parameters?.startDate?.substring(0, 10) ?: "—"
    val endDate = taskStatus.parameters?.endDate?.substring(0, 10) ?: "—"

    // Обогащённые параметры
    val departments = taskStatus.parameters?.departments.orEmpty()
    val materialClasses = taskStatus.parameters?.materialClasses.orEmpty()
    val assetTypes = taskStatus.parameters?.assetTypes.orEmpty()
    val subjectToInventory = taskStatus.parameters?.subjectToInventory == true

    AlertDialog(
        onDismissRequest = { if (isCompleted || isFailed) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Surface(
                shape = RoundedCornerShape(50),
                color = progressColor.copy(alpha = 0.12f),
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when {
                            isCompleted -> Icons.Default.CheckCircle
                            isFailed -> Icons.Default.Error
                            else -> Icons.Default.Sync
                        },
                        contentDescription = null,
                        tint = progressColor,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = when {
                        isCompleted -> "Сессии успешно созданы"
                        isFailed -> "Ошибка создания"
                        else -> "Создание сессий..."
                    },
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Инициатор: ${taskStatus.employeeId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // ============================================================
                // 1. Ошибка / статус
                // ============================================================
                if (isFailed) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = taskStatus.errorMessage ?: "Произошла ошибка при создании",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                } else if (isProcessing) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Обработка данных на сервере…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                // ============================================================
                // 2. Прогресс (крупно)
                // ============================================================
                if (!isFailed) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "${taskStatus.progressPercent}%",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = progressColor,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "готово",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "${taskStatus.createdSessionsCount} / ${taskStatus.totalSessionsToCreate} сессий",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = progressColor,
                            trackColor = progressColor.copy(alpha = 0.15f),
                        )
                    }
                }

                // ============================================================
                // 3. Параметры задачи
                // ============================================================
                Surface(
                    modifier = Modifier.fillMaxWidth(),
//                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Параметры",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
//                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        // Департаменты
                        if (departments.isNotEmpty()) {
                            ParamChips(
                                icon = Icons.Default.Business,
                                label = "Департаменты",
                                items = departments.map { it.display ?: it.code },
                            )
                        }

                        // Классы
                        if (materialClasses.isNotEmpty()) {
                            ParamChips(
                                icon = Icons.AutoMirrored.Filled.Label,
                                label = "Классы SAP",
                                items = materialClasses.map { it.display ?: it.code },
                            )
                        }

                        // Типы
                        if (assetTypes.isNotEmpty()) {
                            ParamChips(
                                icon = Icons.Default.Category,
                                label = "Типы активов",
                                items = assetTypes.map { it.display ?: it.id.toString() },
                            )
                        }

                        // Период
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.DateRange,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Период: $startDate – $endDate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        // Подлежит инвентаризации
                        if (subjectToInventory) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Только подлежащие инвентаризации",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // ============================================================
                // 4. Результаты
                // ============================================================
                if (isCompleted) {
                    // Предупреждение о пустых сессиях
                    if (taskStatus.emptySessionsCount > 0) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Пустых сессий (без активов): ${taskStatus.emptySessionsCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }

                    // Созданные сессии
                    if (taskStatus.createdSessionIds.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
//                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Созданные сессии",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "Всего: ${taskStatus.createdSessionIds.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                CollapsibleSessionIds(
                                    sessionIds = taskStatus.createdSessionIds,
                                    threshold = 5,
                                    onSessionClick = onSessionClick,
                                )
                            }
                        }
                    }
                }

                // ============================================================
                // 5. Кнопка обновления
                // ============================================================
                if (isProcessing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onRefresh) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Обновить статус")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFailed) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                ),
            ) {
                Text(if (isFailed || isProcessing) "Свернуть" else "Понятно")
            }
        },
    )
}

// ============================================================
// Вспомогательный composable — чипы параметров (с раскрытием)
// ============================================================
@Composable
private fun ParamChips(
    icon: ImageVector,
    label: String,
    items: List<String>,
    maxVisible: Int = 5,
) {
    if (items.isEmpty()) return

    var expanded by remember(items) { mutableStateOf(false) }
    val shouldCollapse = items.size > maxVisible
    val visibleItems = if (!shouldCollapse || expanded) items else items.take(maxVisible)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Заголовок
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$label (${items.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Чипы
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            visibleItems.forEach { text ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (shouldCollapse) {
                if (!expanded) {
                    // +N — primary-фон, onPrimary-текст
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { expanded = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "+${items.size - maxVisible}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Default.ExpandMore,
                                contentDescription = "Показать все",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                } else {
                    // Свернуть — surfaceContainerHigh-фон, onSurfaceVariant-текст
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { expanded = false },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.ExpandLess,
                                contentDescription = "Свернуть",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Свернуть",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}


@Preview
@Composable
fun InventorizationProgressDialogPreview(){
    InventorizationProgressDialog(
        taskStatus = InventorizationTaskStatusDto(
            taskId = "ab0556bf-be2a-4db4-8494-ace0d219ad82",
            employeeId = "0000015370",
            status = "completed",
            totalSessionsToCreate = 10,
            createdSessionsCount = 5,
            emptySessionsCount = 1,
            progressPercent = 50,
            createdSessionIds = listOf(572, 573, 574, 575, 576, 577, 578, 579, 580),
            errorMessage = null,
            parameters = InventorizationTaskParametersDto(
                assetTypeIds = listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
                departmentCodes = listOf("RU01050099", "RU01050020", "RU1111", "RU00001", "RU123124"),
                departments = listOf(
                    DepartmentItemDto(
                        code = "RU01450099",
                        name = "Департамент технического обслуживания об",
                        shortname = "M&U",
                        display = "M&U"
                    ),
                    DepartmentItemDto(
                        code = "RU01450002",
                        name = "Служба главного энергетика",
                        shortname = "UTL",
                        display = "UTL"
                    ),
                    DepartmentItemDto(
                        code = "RU01450009",
                        name = "Отдел по эксплуатации зданий и сооружений",
                        shortname = "FAC",
                        display = "FAC"
                    ),
                    DepartmentItemDto(
                        code = "RU01550098",
                        name = "Цех штамповки",
                        shortname = "STAMP",
                        display = "STAMP"
                    ),
                    DepartmentItemDto(
                        code = "RU01150002",
                        name = "Административный отдел",
                        shortname = "GA",
                        display = "GA"
                    ),
                    DepartmentItemDto(
                        code = "RU01450004",
                        name = "Отдел охраны труда и экологии",
                        shortname = "HSE",
                        display = "HSE"
                    ),
                    // Без справочника → shortname/name = null, показываем code
                    DepartmentItemDto(
                        code = "RU01450001",
                        name = null,
                        shortname = null,
                        display = "RU01450001"
                    ),
                    DepartmentItemDto(
                        code = "RU01250099",
                        name = null,
                        shortname = null,
                        display = "RU01250099"
                    ),
                    DepartmentItemDto(
                        code = "RU01400001",
                        name = "Отдел обеспечения качества",
                        shortname = "QA",
                        display = "QA"
                    ),
                ),
                materialClasses = emptyList(),
                startDate = "2026-12-01T00:00:00",
                endDate = "2026-12-31T00:00:00"
            ),
            createdAt = "2026-12-03T13:44:09.356213",
            updatedAt = "2026-12-03T13:44:09.698288"
        ),
        onDismiss = {},
        onRefresh = {},
        onSessionClick = {}
    )
}