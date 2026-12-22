package com.gps.warehouse.ui.assets_screens.inventory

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.gps.warehouse.data.remote.assets_dto.AssetTypeDto
import com.gps.warehouse.data.remote.assets_dto.Departments
import com.gps.warehouse.data.remote.assets_dto.SapAssetClassDto
import com.gps.warehouse.ui.viewmodels.AssetViewModel
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.collections.forEach

// ==================== ДИАЛОГ СОЗДАНИЯ ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInventorySessionDialog(
    assetTypes: List<AssetTypeDto>,
    selectedAssetTypeIds: Set<Int>,
    assetClasses: List<SapAssetClassDto>,
    assetClassesUiState: AssetViewModel.AssetClassesUiState,
    permissionDepartments: List<Departments?>,
    selectedDepartmentCodes: Set<String>,
    selectedMaterialClasses: Set<String>,
    isCreating: Boolean,
    onDismiss: () -> Unit,
    onSelectedAssetTypeIdsChange: (Set<Int>) -> Unit,
    onSelectedDepartmentCodesChange: (Set<String>) -> Unit,
    onSelectedMaterialClassesChange: (Set<String>) -> Unit,
    onCreateSession: (
        assetTypeIds: List<Int>?,
        departmentCodes: List<String>?,
        materialClasses: List<String>?,
        startDate: String?,
        endDate: String?,
        subjectToInventory: Boolean
    ) -> Unit,
    onRetry: () -> Unit,
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Отделы", "Классы", "Типы")

    var startDateTimeMillis by remember { mutableStateOf<Long?>(null) }
    var endDateTimeMillis by remember { mutableStateOf<Long?>(null) }
    val startTimePickerState = rememberTimePickerState()
    val endTimePickerState = rememberTimePickerState()

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    var departmentSearchQuery by remember { mutableStateOf("") }
    var classSearchQuery by remember { mutableStateOf("") }
    var subjectToInventory by remember { mutableStateOf(false) }

    // Фильтрация
    val filteredDepartments = permissionDepartments.filter { dept ->
        dept != null && (
                dept.department?.contains(departmentSearchQuery, ignoreCase = true) == true ||
                        dept.departmentCode?.contains(departmentSearchQuery, ignoreCase = true) == true ||
                        dept.nameGroup?.contains(departmentSearchQuery, ignoreCase = true) == true
                )
    }
    val filteredClasses = assetClasses.filter { cls ->
        cls.materialClass.contains(classSearchQuery, ignoreCase = true) ||
                cls.materialClassName.contains(classSearchQuery, ignoreCase = true)
    }

    fun formatToIso(dateMillis: Long?, hour: Int, minute: Int): String? {
        if (dateMillis == null) return null
        val instant = Instant.ofEpochMilli(dateMillis)
        val zdt = instant.atZone(ZoneOffset.UTC)
        return String.format("%04d-%02d-%02dT%02d:%02d", zdt.year, zdt.monthValue, zdt.dayOfMonth, hour, minute)
    }

    fun getDisplayText(dateMillis: Long?, timeState: TimePickerState): String {
        if (dateMillis == null) return "Выбрать"
        val instant = Instant.ofEpochMilli(dateMillis)
        val zdt = instant.atZone(ZoneOffset.UTC)
        val dateStr = zdt.format(DateTimeFormatter.ofPattern("dd.MM.yy"))
        val timeStr = String.format("%02d:%02d", timeState.hour, timeState.minute)
        return "$dateStr, $timeStr"
    }

    val startFullMillis = remember(startDateTimeMillis, startTimePickerState.hour, startTimePickerState.minute) {
        toDateTimeMillis(startDateTimeMillis, startTimePickerState.hour, startTimePickerState.minute)
    }
    val endFullMillis = remember(endDateTimeMillis, endTimePickerState.hour, endTimePickerState.minute) {
        toDateTimeMillis(endDateTimeMillis, endTimePickerState.hour, endTimePickerState.minute)
    }
    val isEndBeforeStart = startFullMillis != null && endFullMillis != null && endFullMillis < startFullMillis
    val isDateRangeValid = startFullMillis != null && endFullMillis != null && !isEndBeforeStart
    val hasAnySelection = selectedAssetTypeIds.isNotEmpty() || selectedDepartmentCodes.isNotEmpty() || selectedMaterialClasses.isNotEmpty()

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        onDismissRequest = { if (!isCreating) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false), // Позволяет занять почти весь экран
        modifier = Modifier
            .fillMaxWidth(0.95f) // Занимает 95% ширины экрана
            .padding(vertical = 16.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.AddBox, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("Новая инвентаризация", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // === ВКЛАДКИ (компактные) ===
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabs.forEachIndexed { index, title ->
                        SegmentedButton(
                            selected = selectedTabIndex == index,
                            onClick = { if (!isCreating) selectedTabIndex = index },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                            enabled = !isCreating,
                            label = { Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // === ВКЛАДКА "ОТДЕЛЫ" ===
                if (selectedTabIndex == 0) {
                    if (permissionDepartments.isEmpty()) {
                        Text("Нет доступных департаментов", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val tree = remember(permissionDepartments) { buildDepartmentTree(permissionDepartments) }
                        val filteredTree = remember(tree, departmentSearchQuery) { filterDepartmentTree(tree, departmentSearchQuery) }

                        // Поиск
                        OutlinedTextField(
                            value = departmentSearchQuery,
                            onValueChange = { departmentSearchQuery = it },
                            placeholder = { Text("Поиск...") },
                            leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (departmentSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { departmentSearchQuery = "" }) {
                                        Icon(Icons.Default.Clear, "Очистить", Modifier.size(18.dp))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            textStyle = MaterialTheme.typography.bodySmall
                        )

                        Spacer(Modifier.height(4.dp))

                        // Кнопки "Выбрать / Снять" (иконки, чтобы не занимать место)
                        val allVisibleCodes = filteredTree.flatMap { it.allDescendantCodes + listOfNotNull(it.node.departmentCode) }.toSet()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { onSelectedDepartmentCodesChange(selectedDepartmentCodes + allVisibleCodes) }) {
                                    Icon(Icons.Default.SelectAll, "Выбрать все", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onSelectedDepartmentCodesChange(selectedDepartmentCodes - allVisibleCodes) }) {
                                    Icon(Icons.Default.ClearAll, "Снять все", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text(
                                text = "Выбрано: ${selectedDepartmentCodes.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Дерево
                        if (filteredTree.isEmpty() && departmentSearchQuery.isNotBlank()) {
                            Box(modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 80.dp), contentAlignment = Alignment.Center) {
                                Text("Ничего не найдено", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 250.dp)
                                    .verticalScroll(rememberScrollState()) // Вложенный скролл для дерева
                            ) {
                                filteredTree.forEach { node ->
                                    CompactDepartmentTreeNodeItem(
                                        node = node,
                                        selectedDepartmentCodes = selectedDepartmentCodes,
                                        onToggleSubtree = { codes, select ->
                                            if (select) onSelectedDepartmentCodesChange(selectedDepartmentCodes + codes)
                                            else onSelectedDepartmentCodesChange(selectedDepartmentCodes - codes)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // === ВКЛАДКА "КЛАССЫ" ===
                if (selectedTabIndex == 1) {
                    OutlinedTextField(
                        value = classSearchQuery,
                        onValueChange = { classSearchQuery = it },
                        placeholder = { Text("Поиск...") },
                        leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        textStyle = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(4.dp))

                    when (assetClassesUiState) {
                        is AssetViewModel.AssetClassesUiState.Loading -> {
                            Box(modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }
                        is AssetViewModel.AssetClassesUiState.Error -> {
                            Column {
                                Text("Ошибка: ${assetClassesUiState.message}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = onRetry, enabled = !isCreating) { Text("Повторить") }
                            }
                        }
                        else -> {
                            if (filteredClasses.isEmpty() && classSearchQuery.isNotBlank()) {
                                Text("Ничего не найдено", style = MaterialTheme.typography.bodySmall)
                            } else if (filteredClasses.isNotEmpty()) {
                                val allClassCodes = filteredClasses.map { it.materialClass }.toSet()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(onClick = { onSelectedMaterialClassesChange(selectedMaterialClasses + allClassCodes) }) {
                                            Icon(Icons.Default.SelectAll, "Выбрать все", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { onSelectedMaterialClassesChange(selectedMaterialClasses - allClassCodes) }) {
                                            Icon(Icons.Default.ClearAll, "Снять все", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Text("Выбрано: ${selectedMaterialClasses.intersect(allClassCodes).size}", style = MaterialTheme.typography.labelSmall)
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    filteredClasses.forEach { cls ->
                                        val isSelected = selectedMaterialClasses.contains(cls.materialClass)
                                        FilterChip(
                                            selected = isSelected,
                                            enabled = !isCreating,
                                            onClick = {
                                                val newSet = if (isSelected) selectedMaterialClasses - cls.materialClass
                                                else selectedMaterialClasses + cls.materialClass
                                                onSelectedMaterialClassesChange(newSet)
                                            },
                                            label = {
                                                Text(
                                                    text = "${cls.materialClass} · ${cls.materialClassShort}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = if (isSelected) {
                                                { Icon(Icons.Default.Check, null, Modifier.size(14.dp)) }
                                            } else null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // === ВКЛАДКА "ТИПЫ" ===
                if (selectedTabIndex == 2) {
                    if (assetTypes.isEmpty()) {
                        Text("Нет доступных типов", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val allTypeIds = assetTypes.map { it.assetTypeId }.toSet()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { onSelectedAssetTypeIdsChange(allTypeIds) }) {
                                    Icon(Icons.Default.SelectAll, "Выбрать все", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onSelectedAssetTypeIdsChange(emptySet()) }) {
                                    Icon(Icons.Default.ClearAll, "Снять все", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text("Выбрано: ${selectedAssetTypeIds.size}", style = MaterialTheme.typography.labelSmall)
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            assetTypes.forEach { type ->
                                val isSelected = selectedAssetTypeIds.contains(type.assetTypeId)
                                FilterChip(
                                    selected = isSelected,
                                    enabled = !isCreating,
                                    onClick = {
                                        val newSet = if (isSelected) selectedAssetTypeIds - type.assetTypeId
                                        else selectedAssetTypeIds + type.assetTypeId
                                        onSelectedAssetTypeIdsChange(newSet)
                                    },
                                    label = {
                                        Text(
                                            text = type.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = if (isSelected) {
                                        { Icon(Icons.Default.Check, null, Modifier.size(14.dp)) }
                                    } else null
                                )
                            }
                        }
                    }
                }

                // === ОБЩИЕ НАСТРОЙКИ (чекбокс + даты) ===
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                // Чекбокс
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { subjectToInventory = !subjectToInventory }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = subjectToInventory,
                        onCheckedChange = { subjectToInventory = it },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Включить в опись", style = MaterialTheme.typography.bodySmall)
                }

                // Даты — компактные кнопки
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // === ДАТЫ (с подписями) ===
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Начало
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Начало",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                            )
                            OutlinedButton(
                                onClick = { showStartDatePicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isCreating,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (startDateTimeMillis != null) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    Icons.Default.CalendarToday,
                                    null,
                                    Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    getDisplayText(startDateTimeMillis, startTimePickerState),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Конец
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Окончание",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                            )
                            OutlinedButton(
                                onClick = { showEndDatePicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isCreating,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (endDateTimeMillis != null) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    Icons.Default.CalendarToday,
                                    null,
                                    Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    getDisplayText(endDateTimeMillis, endTimePickerState),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (isEndBeforeStart) {
                    Text("Окончание раньше начала", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        // Кнопки внизу (вынесены из стандартных, чтобы не зависеть от размера)
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss, enabled = !isCreating) {
                    Text("Отмена", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (!isDateRangeValid || !hasAnySelection || isCreating) return@Button
                        onCreateSession(
                            selectedAssetTypeIds.toList().takeIf { it.isNotEmpty() },
                            selectedDepartmentCodes.toList().takeIf { it.isNotEmpty() },
                            selectedMaterialClasses.toList().takeIf { it.isNotEmpty() },
                            formatToIso(startDateTimeMillis, startTimePickerState.hour, startTimePickerState.minute),
                            formatToIso(endDateTimeMillis, endTimePickerState.hour, endTimePickerState.minute),
                            subjectToInventory
                        )
                    },
                    enabled = isDateRangeValid && hasAnySelection && !isCreating
                ) {
                    if (isCreating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text("Создать", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        dismissButton = null // Убрали стандартный dismissButton, используем Row в confirmButton
    )

    // === ДИАЛОГИ ДАТ И ВРЕМЕНИ ===
    if (showStartDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = startDateTimeMillis)
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    startDateTimeMillis = state.selectedDateMillis
                    showStartDatePicker = false
                    if (state.selectedDateMillis != null) showStartTimePicker = true
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showStartDatePicker = false }) { Text("Отмена") } }
        ) { DatePicker(state = state) }
    }
    if (showStartTimePicker) {
        TimePickerDialog(
            onDismissRequest = { showStartTimePicker = false },
            confirmButton = { TextButton(onClick = { showStartTimePicker = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showStartTimePicker = false }) { Text("Отмена") } }
        ) { TimePicker(state = startTimePickerState) }
    }
    if (showEndDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = endDateTimeMillis)
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    endDateTimeMillis = state.selectedDateMillis
                    showEndDatePicker = false
                    if (state.selectedDateMillis != null) showEndTimePicker = true
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showEndDatePicker = false }) { Text("Отмена") } }
        ) { DatePicker(state = state) }
    }
    if (showEndTimePicker) {
        TimePickerDialog(
            onDismissRequest = { showEndTimePicker = false },
            confirmButton = { TextButton(onClick = { showEndTimePicker = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showEndTimePicker = false }) { Text("Отмена") } }
        ) { TimePicker(state = endTimePickerState) }
    }
}


fun toDateTimeMillis(dateMillis: Long?, hour: Int, minute: Int): Long? {
    if (dateMillis == null) return null
    val instant = Instant.ofEpochMilli(dateMillis)
    val zdt = instant.atZone(ZoneOffset.UTC)
        .withHour(hour).withMinute(minute).withSecond(0).withNano(0)
    return zdt.toInstant().toEpochMilli()
}


/**
 * Фильтрует дерево департаментов по поисковому запросу.
 * Возвращает список корневых узлов с сохранённой иерархией —
 * показываются только совпадающие узлы и их предки.
 */
fun filterDepartmentTree(
    nodes: List<DepartmentTreeNode>,
    query: String
): List<DepartmentTreeNode> {
    if (query.isBlank()) return nodes

    fun filterNode(node: DepartmentTreeNode): DepartmentTreeNode? {
        val currentMatches = (node.node.department?.contains(query, ignoreCase = true) == true) ||
                (node.node.departmentCode?.contains(query, ignoreCase = true) == true) ||
                (node.node.nameGroup?.contains(query, ignoreCase = true) == true)

        // Если сам узел совпал — оставляем ВСЕХ его детей (не фильтруем),
        // чтобы пользователь видел полную структуру совпавшего департамента.
        if (currentMatches) {
            return node   // ← дети остаются как есть
        }

        // Иначе — фильтруем детей, и если кто-то из них совпал — оставляем узел
        val filteredChildren = node.children.mapNotNull { filterNode(it) }

        return if (filteredChildren.isNotEmpty()) {
            node.copy(children = filteredChildren)
        } else {
            null
        }
    }

    return nodes.mapNotNull { filterNode(it) }
}


@Composable
fun TimePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        text = { content() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    )
}

/**
 * Строит иерархическое дерево департаментов.
 *
 * ВАЖНО: parent_department в API содержит name_group родителя (а не department_code!).
 * Поэтому ключом дерева является name_group.
 * Используем epartmentCode как fallback-ключ, если nameGroup пустой. DepartmentCode тоже уникален.
 */
fun buildDepartmentTree(departments: List<Departments?>): List<DepartmentTreeNode> {
    // Ключ узла: nameGroup → departmentCode → department
    fun keyOf(d: Departments): String? =
        d.nameGroup?.takeIf { it.isNotBlank() }
            ?: d.departmentCode?.takeIf { it.isNotBlank() }
            ?: d.department?.takeIf { it.isNotBlank() }

    val validDepartments = departments.filter { it != null && keyOf(it) != null }

    val nodeMap = validDepartments.associateBy { keyOf(it!!)!! }

    // Дополнительные карты для поиска родителя по department и departmentCode
    val byDepartment = validDepartments.associateBy { it!!.department }
    val byDepartmentCode = validDepartments.associateBy { it!!.departmentCode }

    // Группируем детей по parentDepartment
    val childrenMap = validDepartments.groupBy { it?.parentDepartment }

    // Найти узел по parentDepartment: сначала по nameGroup, потом по department, потом по departmentCode
    fun findParentKey(parentRef: String?): String? {
        if (parentRef.isNullOrBlank()) return null
        // 1. По nameGroup
        nodeMap[parentRef]?.let { return keyOf(it) }
        // 2. По department (человеческое название)
        byDepartment[parentRef]?.let { return keyOf(it) }
        // 3. По departmentCode
        byDepartmentCode[parentRef]?.let { return keyOf(it) }
        return null
    }

    fun buildNode(key: String, visited: MutableSet<String> = mutableSetOf()): DepartmentTreeNode? {
        if (visited.contains(key)) return null
        visited.add(key)

        val node = nodeMap[key] ?: return null

        // Дети — это те, у кого parentDepartment ссылается на этот узел
        // (по nameGroup, department или departmentCode)
        val children = validDepartments
            .filter { child ->
                val childKey = keyOf(child!!) ?: return@filter false
                if (childKey == key) return@filter false   // не сам себя
                val parentRef = child.parentDepartment
                if (parentRef.isNullOrBlank()) return@filter false
                findParentKey(parentRef) == key
            }
            .mapNotNull { child -> buildNode(keyOf(child!!)!!, visited) }

        val allDescendantCodes = children.flatMap { child ->
            child.allDescendantCodes + listOfNotNull(child.node.departmentCode?.takeIf { it.isNotBlank() })
        }.toSet()

        return DepartmentTreeNode(node, children, allDescendantCodes)
    }

    // Корни: parentDepartment = "H" / null / пустой / не найден в дереве
    return validDepartments.filter { dept ->
        val parentRef = dept!!.parentDepartment
        parentRef.isNullOrBlank() || parentRef == "H" || findParentKey(parentRef) == null
    }.mapNotNull { buildNode(keyOf(it!!)!!) }
}