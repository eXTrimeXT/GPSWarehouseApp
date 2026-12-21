package com.gps.warehouse.ui.assets_screens.inventory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

//@Composable
//fun SyncStatusBar(
//    pendingCount: Int,
//    isOnline: Boolean,
//    isSessionCompleted: Boolean,
//    modifier: Modifier = Modifier,
//    onSyncClick: (() -> Unit)? = null
//) {
//    // Анимация появления
//    AnimatedVisibility(
//        visible = pendingCount > 0 || !isOnline,
//        enter = fadeIn() + expandVertically(),
//        exit = fadeOut() + shrinkVertically(),
//        modifier = modifier.fillMaxWidth()
//    ) {
//        Card(
//            colors = CardDefaults.cardColors(
//                containerColor = when {
//                    !isOnline -> MaterialTheme.colorScheme.errorContainer
//                    isSessionCompleted -> MaterialTheme.colorScheme.tertiaryContainer
//                    else -> MaterialTheme.colorScheme.primaryContainer
//                }
//            ),
//            modifier = Modifier
//                .padding(horizontal = 16.dp, vertical = 4.dp)
//                .then(if (onSyncClick != null && isOnline && !isSessionCompleted && pendingCount > 0) Modifier.clickable { onSyncClick() } else Modifier)
//        ) {
//            Row(
//                modifier = Modifier.padding(8.dp),
//                verticalAlignment = Alignment.CenterVertically
//            ) {
//                Icon(
//                    imageVector = when {
//                        !isOnline -> Icons.Default.CloudOff
//                        isSessionCompleted -> Icons.Default.Lock
//                        else -> Icons.Default.SyncProblem
//                    },
//                    contentDescription = null,
//                    tint = MaterialTheme.colorScheme.onPrimaryContainer
//                )
//                Spacer(Modifier.width(8.dp))
//                Column {
//                    Text(
//                        text = when {
//                            !isOnline -> "Нет подключения к сети.\nОжидают синхронизации: $pendingCount"
//                            isSessionCompleted -> "Сессия завершена. Только просмотр."
//                            else -> "$pendingCount сканирований ожидают синхронизации"
//                        },
//                        style = MaterialTheme.typography.labelMedium,
//                        color = MaterialTheme.colorScheme.onPrimaryContainer
//                    )
//                    if (pendingCount > 0 && isOnline && !isSessionCompleted) {
//                        Text(
//                            text = "Нажмите для синхронизации",
//                            style = MaterialTheme.typography.labelSmall,
//                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
//                        )
//                    }
//                }
//            }
//        }
//    }
//}


enum class SessionSyncContext { GLOBAL, SESSION_LIST_ITEM }

@Composable
fun SyncStatusBar(
    pendingCount: Int,
    isOnline: Boolean,
    isSessionCompleted: Boolean = false,
    modifier: Modifier = Modifier,
    onSyncClick: (() -> Unit)? = null,
    context: SessionSyncContext = SessionSyncContext.GLOBAL
) {
    // Показываем бар, если есть несохраненные действия ИЛИ нет сети (для глобального контекста)
    val isVisible = pendingCount > 0 || (!isOnline && context == SessionSyncContext.GLOBAL)

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier.fillMaxWidth()
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = when {
                    !isOnline -> MaterialTheme.colorScheme.errorContainer
                    isSessionCompleted -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
            ),
            modifier = Modifier
                .padding(
                    horizontal = if (context == SessionSyncContext.GLOBAL) 16.dp else 8.dp,
                    vertical = 4.dp
                )
                .then(if (onSyncClick != null && isOnline && pendingCount > 0) Modifier.clickable { onSyncClick() } else Modifier)
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = when {
                        !isOnline -> Icons.Default.CloudOff
                        isSessionCompleted -> Icons.Default.Lock
                        else -> Icons.Default.SyncProblem
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(if (context == SessionSyncContext.SESSION_LIST_ITEM) 16.dp else 20.dp)
                )
                Spacer(Modifier.width(8.dp))

                val text = when (context) {
                    SessionSyncContext.GLOBAL -> {
                        if (!isOnline) "Нет сети. Ожидают синхронизации: $pendingCount"
                        else if (isSessionCompleted) "Сессия завершена"
                        else {
                            "Ожидают синхронизации: $pendingCount\nНажмите для синхронизации..."
                        }
                    }
                    SessionSyncContext.SESSION_LIST_ITEM -> {
                        if (isOnline) {
                            "Ожидают синхронизации: $pendingCount\nНажмите для синхронизации..."
                        } else {
                            "Ожидают синхронизации: $pendingCount"
                        }
                    }
                }

                Text(
                    text = text,
                    style = if (context == SessionSyncContext.SESSION_LIST_ITEM) MaterialTheme.typography.labelSmall
                    else MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Preview
@Composable
fun SyncStatusBarPreviewOffline(){
    SyncStatusBar(
        pendingCount = 12,
        isOnline = false,
        isSessionCompleted = false
    )
}

@Preview
@Composable
fun SyncStatusBarPreviewOnline(){
    SyncStatusBar(
        pendingCount = 12,
        isOnline = true,
        isSessionCompleted = false
    )
}

@Preview
@Composable
fun SyncStatusBarPreviewOfflineCompleted(){
    SyncStatusBar(
        pendingCount = 12,
        isOnline = true,
        isSessionCompleted = true
    )
}

@Preview
@Composable
fun SyncStatusBarPreviewOfflineTestList(){
    SyncStatusBar(
        pendingCount = 12,
        isOnline = true,
        isSessionCompleted = false,
        context = SessionSyncContext.SESSION_LIST_ITEM,
    )
}