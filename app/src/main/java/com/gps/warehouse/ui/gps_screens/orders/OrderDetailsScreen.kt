package com.gps.warehouse.ui.gps_screens.orders

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.gps_dto.MaterialDto
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.viewmodels.MainViewModel
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SplashLoadingScreen
import com.gps.warehouse.utils.BarcodeParser
import com.gps.warehouse.utils.ScannerManager
import kotlinx.coroutines.delay

@Composable
fun ReceiveMaterialsScreen(
    orderNumber: String,
    navController: NavHostController,
    mainViewModel: MainViewModel
) {
    val orderMaterialsState by mainViewModel.orderMaterialsState.collectAsState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var searchQuery by remember { mutableStateOf("") }

    var editingMaterial by remember { mutableStateOf<MaterialDto?>(null) }
    var isNewMaterial by remember { mutableStateOf(false) }
    var dialogQty by remember { mutableStateOf("1") }
    var showEditConfirmDialog by remember { mutableStateOf(false) }

    var showManualAddDialog by remember { mutableStateOf(false) }
    var manualMaterialArticle by remember { mutableStateOf("") }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var materialToDelete by remember { mutableStateOf<MaterialDto?>(null) }

    var highlightedArticle by remember { mutableStateOf<String?>(null) }

    // Статус сети
    val isOnline by mainViewModel.isOnline.collectAsState()

    LaunchedEffect(highlightedArticle) {
        if (highlightedArticle != null) {
            delay(2000)
            highlightedArticle = null
        }
    }

    val scannerManager = remember { ScannerManager(context) }

    LaunchedEffect(orderNumber, isOnline) {
        if (isOnline) mainViewModel.loadMaterials(orderNumber)
    }

    LaunchedEffect(Unit) {
        scannerManager.barcodeFlow.collect { scannedData ->
            if (scannedData.isNotEmpty()) {
                handleScanForReceive(
                    scannedData = scannedData,
                    context = context,
                    currentMaterials = (orderMaterialsState as? MainViewModel.OrderMaterialsState.Loaded)?.materials ?: emptyList(),
                    onMaterialNotFound = { article ->
                        isNewMaterial = true
                        editingMaterial = MaterialDto(
                            id = "",
                            material = article,
                            qty = "1",
                            name = null,
                            status = "new"
                        )
                        dialogQty = "1"
                    }
                )
            }
        }
    }

    DisposableEffect(Unit) {
        scannerManager.init()
        onDispose { scannerManager.release() }
    }

    // === Диалог ручного ввода артикула ===
    if (showManualAddDialog) {
        AlertDialog(
            onDismissRequest = {
                showManualAddDialog = false
                manualMaterialArticle = ""
            },
            title = { Text("Добавить материал") },
            text = {
                Column {
                    Text(
                        text = "Введите артикул материала или отсканируйте штрихкод",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    OutlinedTextField(
                        value = manualMaterialArticle,
                        onValueChange = { manualMaterialArticle = it },
                        label = { Text("Артикул материала") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = {
                                Toast.makeText(context, "Отсканируйте штрихкод", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Сканировать")
                            }
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (manualMaterialArticle.isNotBlank()) {
                            isNewMaterial = true
                            editingMaterial = MaterialDto(
                                id = "",
                                material = manualMaterialArticle.trim(),
                                qty = "1",
                                name = null,
                                status = "new"
                            )
                            dialogQty = "1"
                            showManualAddDialog = false
                        }
                    },
                    enabled = manualMaterialArticle.isNotBlank()
                ) { Text("Далее") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showManualAddDialog = false
                    manualMaterialArticle = ""
                }) { Text("Отмена") }
            }
        )
    }

    // === Диалог ввода количества ===
    if (editingMaterial != null && !showEditConfirmDialog) {
        EditQtyDialog(
            qty = dialogQty,
            onDismiss = {
                editingMaterial = null
                isNewMaterial = false
            },
            onConfirm = { newQty ->
                if (newQty.toIntOrNull() != null && newQty.toInt() > 0) {
                    dialogQty = newQty
                    showEditConfirmDialog = true
                } else {
                    Toast.makeText(context, "Введите корректное число > 0", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // === Диалог подтверждения изменения / добавления ===
    if (showEditConfirmDialog && editingMaterial != null) {
        val actionText = if (isNewMaterial) "добавить" else "изменить"
        AlertDialog(
            onDismissRequest = {
                showEditConfirmDialog = false
                editingMaterial = null
                isNewMaterial = false
            },
            title = { Text("Подтвердите $actionText") },
            text = {
                if (isNewMaterial) {
                    Text("Добавить материал ${editingMaterial!!.material} в заказ в количестве ${dialogQty}?")
                } else {
                    Text("Изменить количество для ${editingMaterial!!.material} на ${dialogQty}?")
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (isNewMaterial) {
                        mainViewModel.addNewMaterialToOrder(
                            order = orderNumber,
                            material = editingMaterial!!.material,
                            qty = dialogQty.toIntOrNull() ?: 1,
                            onSuccess = {
                                showEditConfirmDialog = false
                                editingMaterial = null
                                isNewMaterial = false
                                Toast.makeText(context, "Материал добавлен", Toast.LENGTH_SHORT).show()
                            },
                            onError = { msg ->
                                Toast.makeText(context, "Ошибка: $msg", Toast.LENGTH_SHORT).show()
                                showEditConfirmDialog = false
                            }
                        )
                    } else {
                        mainViewModel.changeMaterialOnServer(
                            order = orderNumber,
                            material = editingMaterial!!.material,
                            qty = dialogQty.toIntOrNull() ?: 1,
                            idMat = editingMaterial!!.id,
                            onSuccess = {
                                showEditConfirmDialog = false
                                editingMaterial = null
                                Toast.makeText(context, "Количество обновлено", Toast.LENGTH_SHORT).show()
                            },
                            onError = { msg ->
                                Toast.makeText(context, "Ошибка: $msg", Toast.LENGTH_SHORT).show()
                                showEditConfirmDialog = false
                            }
                        )
                    }
                }) { Text("Да") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showEditConfirmDialog = false
                    editingMaterial = null
                    isNewMaterial = false
                }) { Text("Отмена") }
            }
        )
    }

    // === Диалог подтверждения удаления ===
    if (showDeleteConfirmDialog && materialToDelete != null) {
        AlertDialog(
            onDismissRequest = {
                showDeleteConfirmDialog = false
                materialToDelete = null
            },
            title = { Text("Подтвердите удаление") },
            text = { Text("Удалить материал ${materialToDelete!!.material} из заказа?") },
            confirmButton = {
                Button(onClick = {
                    mainViewModel.deleteMaterialFromServer(
                        order = orderNumber,
                        material = materialToDelete!!.material,
                        idMat = materialToDelete!!.id,
                        onSuccess = {
                            showDeleteConfirmDialog = false
                            materialToDelete = null
                            Toast.makeText(context, "Материал удален", Toast.LENGTH_SHORT).show()
                        },
                        onError = { msg ->
                            Toast.makeText(context, "Ошибка: $msg", Toast.LENGTH_SHORT).show()
                            showDeleteConfirmDialog = false
                        }
                    )
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDeleteConfirmDialog = false
                    materialToDelete = null
                }) { Text("Отмена") }
            }
        )
    }

    // ─── ИЗМЕНЕНИЕ: orderMaterialsState вместо uiState ───
    ReceiveMaterialsContent(
        orderNumber = orderNumber,
        orderMaterialsState = orderMaterialsState,
        searchQuery = searchQuery,
        highlightedArticle = highlightedArticle,
        listState = listState,
        onSearchQueryChange = { searchQuery = it },
        onEditClick = { material ->
            isNewMaterial = false
            editingMaterial = material
            dialogQty = material.qty
        },
        onAddManualClick = {
            manualMaterialArticle = ""
            showManualAddDialog = true
        },
        onDeleteClick = { material ->
            materialToDelete = material
            showDeleteConfirmDialog = true
        },
        onRetry = { mainViewModel.loadMaterials(orderNumber) },
        onBackClick = {
            if (navController.previousBackStackEntry != null) {
                navController.popBackStack()
            }
        },
    )
}

private fun handleScanForReceive(
    scannedData: String,
    context: Context,
    currentMaterials: List<MaterialDto>,
    onMaterialNotFound: (String) -> Unit
) {
    val parsedData = BarcodeParser.parse(scannedData)
    if (parsedData == null) {
        Toast.makeText(context, "Ошибка распознавания данных", Toast.LENGTH_SHORT).show()
        return
    }

    val article = parsedData.material.trim()
    if (article.isEmpty()) {
        Toast.makeText(context, "Неверный код: отсутствует артикул", Toast.LENGTH_SHORT).show()
        return
    }

    val existing = currentMaterials.firstOrNull { it.material.equals(article, ignoreCase = true) }
    if (existing == null) {
        onMaterialNotFound(article)
    }
}

@Composable
fun ReceiveMaterialsContent(
    orderNumber: String,
    // ─── ИЗМЕНЕНИЕ: OrderMaterialsState вместо UiState ───
    orderMaterialsState: MainViewModel.OrderMaterialsState,
    searchQuery: String,
    highlightedArticle: String?,
    listState: LazyListState,
    onSearchQueryChange: (String) -> Unit,
    onEditClick: (MaterialDto) -> Unit,
    onAddManualClick: () -> Unit,
    onDeleteClick: (MaterialDto) -> Unit,
    onRetry: () -> Unit,
    onBackClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MyCustomActionBar(
            onBackClick = onBackClick,
            text = "Заказ: $orderNumber",
            actionButton = {
                IconButton(onClick = onAddManualClick) {
                    Icon(
                        Icons.Default.AddBox,
                        contentDescription = "Добавить вручную",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 1.dp
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                label = { Text("Поиск...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Очистить")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                singleLine = true
            )
        }

        // ─── ИЗМЕНЕНИЕ: when (orderMaterialsState) ───
        when (orderMaterialsState) {
            is MainViewModel.OrderMaterialsState.Loading -> {
                SplashLoadingScreen()
            }

            is MainViewModel.OrderMaterialsState.Idle -> {
                SplashLoadingScreen()
            }

            is MainViewModel.OrderMaterialsState.Loaded -> {
                val allMaterials = orderMaterialsState.materials

                val validMaterials = allMaterials.filter {
                    !it.material.isNullOrBlank() && !it.qty.isNullOrBlank()
                }

                val filteredMaterials = if (searchQuery.isBlank()) {
                    validMaterials
                } else {
                    val query = searchQuery.lowercase()
                    validMaterials.filter {
                        it.material?.lowercase()?.contains(query) == true ||
                                (it.name?.lowercase()?.contains(query) ?: false)
                    }
                }

                if (filteredMaterials.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (validMaterials.isEmpty())
                                    "В заказе нет материалов"
                                else
                                    "Ничего не найдено по запросу \"$searchQuery\"",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (validMaterials.isEmpty()) {
                                Button(onClick = onRetry) {
                                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Обновить")
                                }
                            } else if (searchQuery.isNotEmpty()) {
                                TextButton(onClick = { onSearchQueryChange("") }) {
                                    Text("Сбросить поиск")
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Найдено: ${filteredMaterials.size} из ${validMaterials.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Start).padding(start = 16.dp)
                    )
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredMaterials, key = { it.id }) { material ->
                            val isHighlighted = material.material == highlightedArticle
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                border = if (isHighlighted)
                                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = material.material ?: "—",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (!material.name.isNullOrBlank()) {
                                            Text(
                                                text = material.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        val qtyValue = material.qty?.toIntOrNull() ?: 0
                                        Text(
                                            text = "Количество: $qtyValue",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    if (material.status == "new") {
                                        IconButton(onClick = { onEditClick(material) }) {
                                            Icon(
                                                Icons.Default.Edit,
                                                "Изменить кол-во",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onDeleteClick(material) }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                "Удалить",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            is MainViewModel.OrderMaterialsState.Error -> {
                ErrorStateView(
                    message = orderMaterialsState.message,
                    onRetry = onRetry,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun EditQtyDialog(
    qty: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var qtyFieldValue by remember(qty) {
        mutableStateOf(TextFieldValue(text = qty, selection = TextRange(qty.length)))
    }
    val quantityFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { quantityFocusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Введите количество") },
        text = {
            OutlinedTextField(
                value = qtyFieldValue,
                onValueChange = { newValue ->
                    if (newValue.text.all { it.isDigit() } || newValue.text.isEmpty()) {
                        qtyFieldValue = newValue.copy(selection = TextRange(newValue.text.length))
                    }
                },
                label = { Text("Количество") },
                modifier = Modifier.fillMaxWidth().focusRequester(quantityFocusRequester),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = qtyFieldValue.text.toIntOrNull()?.let { it <= 0 } == true
            )
            if (qtyFieldValue.text.toIntOrNull()?.let { it <= 0 } == true) {
                Text(
                    "Введите число больше 0",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qtyInt = qtyFieldValue.text.toIntOrNull()
                    if (qtyInt != null && qtyInt > 0) {
                        onConfirm(qtyFieldValue.text)
                    }
                },
                enabled = qtyFieldValue.text.toIntOrNull()?.let { it > 0 } == true
            ) { Text("Далее") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

// --- PREVIEW ---
@Preview(showBackground = true, name = "Receive - List")
@Composable
fun ReceivePreviewList() {
    val fakeMaterials = listOf(
        MaterialDto(id = "1", material = "MAT-001", qty = "5", name = "Деталь А", status = "new"),
        MaterialDto(id = "2", material = "MAT-002", qty = "10", name = "Деталь Б", status = "new")
    )
    ReceiveMaterialsContent(
        orderNumber = "GPS_ORDER_123",
        orderMaterialsState = MainViewModel.OrderMaterialsState.Loaded(fakeMaterials, "GPS_ORDER_123"),
        searchQuery = "",
        highlightedArticle = "MAT-001",
        listState = rememberLazyListState(),
        onSearchQueryChange = {},
        onEditClick = {},
        onAddManualClick = {},
        onDeleteClick = {},
        onRetry = {},
        onBackClick = {}
    )
}

@Preview(showBackground = true, name = "Receive - Empty")
@Composable
fun ReceivePreviewEmpty() {
    ReceiveMaterialsContent(
        orderNumber = "GPS_ORDER_123",
        orderMaterialsState = MainViewModel.OrderMaterialsState.Loaded(emptyList(), "GPS_ORDER_123"),
        searchQuery = "",
        highlightedArticle = null,
        listState = rememberLazyListState(),
        onSearchQueryChange = {},
        onEditClick = {},
        onAddManualClick = {},
        onDeleteClick = {},
        onRetry = {},
        onBackClick = {}
    )
}