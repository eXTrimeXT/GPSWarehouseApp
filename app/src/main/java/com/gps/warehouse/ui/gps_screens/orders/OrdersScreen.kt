package com.gps.warehouse.ui.gps_screens.orders

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.gps.warehouse.data.remote.gps_dto.OrderDto
import com.gps.warehouse.data.remote.gps_dto.Rules
import com.gps.warehouse.ui.components.ErrorStateView
import com.gps.warehouse.ui.viewmodels.MainViewModel
import com.gps.warehouse.ui.components.MyCustomActionBar
import com.gps.warehouse.ui.components.SplashLoadingScreen

private val statusFilters = listOf(
    "all" to Icons.AutoMirrored.Filled.List,
    "new" to Icons.Default.AddCircle,
    "sent" to Icons.Default.PresentToAll,
    "inway" to Icons.Default.AirportShuttle,
)

@Composable
fun OrdersScreen(
    navController: NavHostController,
    mainViewModel: MainViewModel
) {
    val ordersState by mainViewModel.ordersState.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf("all") }

    // Статус сети
    val isOnline by mainViewModel.isOnline.collectAsState()

    LaunchedEffect(Unit, isOnline) {
        if (isOnline) mainViewModel.loadOrders()
    }

    OrdersContent(
        ordersState = ordersState,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        selectedStatus = selectedStatus,
        onStatusSelected = { selectedStatus = it },
        onOrderClick = { orderNumber ->
            navController.navigate("receive/$orderNumber")
        },
        onBackClick = {
            if (navController.previousBackStackEntry != null) {
                navController.popBackStack()
            }
        },
        onRetryClick = { mainViewModel.loadOrders() }
    )
}

@Composable
fun OrdersContent(
    // ─── ИЗМЕНЕНИЕ: OrdersState вместо UiState ───
    ordersState: MainViewModel.OrdersState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedStatus: String,
    onStatusSelected: (String) -> Unit,
    onOrderClick: (String) -> Unit,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MyCustomActionBar(onBackClick = onBackClick, text = "Список заказов")

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    label = { Text("Поиск по заказу или SAP") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Очистить")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    statusFilters.forEach { (status, icon) ->
                        val isSelected = selectedStatus == status
                        val tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        }

                        IconButton(
                            onClick = { onStatusSelected(status) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = status,
                                tint = tint,
                                modifier = Modifier.size(if (isSelected) 28.dp else 24.dp)
                            )
                        }
                    }
                }
            }
        }

        // ─── ИЗМЕНЕНИЕ: when (ordersState) ───
        when (ordersState) {
            is MainViewModel.OrdersState.Loading -> {
                SplashLoadingScreen()
            }

            is MainViewModel.OrdersState.Idle -> {
                SplashLoadingScreen()
            }

            is MainViewModel.OrdersState.Loaded -> {
                val allOrders = ordersState.orders.filter { order ->
                    !(order.status == "done" || order.status == "dispute")
                }

                val filteredOrders = allOrders.filter { order ->
                    val statusMatch = if (selectedStatus == "all") true
                    else order.status == selectedStatus

                    val query = searchQuery.lowercase()
                    val searchMatch = query.isEmpty() ||
                            order.orderNumber.lowercase().contains(query) ||
                            (order.sapOrder?.lowercase()?.contains(query) ?: false)
                    statusMatch && searchMatch
                }

                if (filteredOrders.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Ничего не найдено")
                            if (allOrders.isNotEmpty()) {
                                TextButton(onClick = {
                                    onSearchQueryChange("")
                                    onStatusSelected("all")
                                }) {
                                    Text("Сбросить фильтры")
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Найдено: ${filteredOrders.size} из ${allOrders.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Start).padding(start = 16.dp)
                    )
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredOrders) { order ->
                            OrderCard(
                                order = order,
                                onClick = { onOrderClick(order.orderNumber) }
                            )
                        }
                    }
                }
            }

            is MainViewModel.OrdersState.Error -> {
                ErrorStateView(
                    message = ordersState.message,
                    onRetry = onRetryClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// --- PREVIEW ---
@Preview(showBackground = true, name = "Orders - Loaded")
@Composable
fun OrdersPreviewLoaded() {
    val fakeOrders = listOf(
        OrderDto(
            id = "217",
            orderNumber = "GPS_ORDER_217",
            sapOrder = "SAP-12345",
            dispatch = null,
            invoice = null,
            doc = null,
            fiNum = null,
            dateCreate = "2026-04-20 15:38:13",
            dateSent = "2026-04-21 10:00:00",
            dateInWay = "2026-04-22 12:30:00",
            dateDone = "2026-04-23 09:15:00",
            status = "new",
            qty = "10",
            rules = Rules(ps = "1", pda = "1")
        ),
        OrderDto(
            id = "216",
            orderNumber = "GPS_ORDER_216",
            sapOrder = null,
            dispatch = null,
            invoice = null,
            doc = null,
            fiNum = null,
            dateCreate = "2026-04-06 15:45:06",
            dateSent = null,
            dateInWay = null,
            dateDone = "2026-04-07 18:00:00",
            status = "new",
            qty = "5",
            rules = Rules(ps = "1", pda = "1")
        ),
        OrderDto(
            id = "216",
            orderNumber = "GPS_ORDER_216",
            sapOrder = null,
            dispatch = null,
            invoice = null,
            doc = null,
            fiNum = null,
            dateCreate = "2026-04-06 15:45:06",
            dateSent = null,
            dateInWay = null,
            dateDone = "2026-04-07 18:00:00",
            status = "done",
            qty = "5",
            rules = Rules(ps = "1", pda = "1")
        )
    )
    OrdersContent(
        ordersState = MainViewModel.OrdersState.Loaded(fakeOrders),
        searchQuery = "",
        onSearchQueryChange = {},
        selectedStatus = "all",
        onStatusSelected = {},
        onOrderClick = {},
        onBackClick = {},
        onRetryClick = {}
    )
}