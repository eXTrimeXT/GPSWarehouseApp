package com.gps.warehouse.ui.assets_screens.inventory

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gps.warehouse.data.remote.assets_dto.DepartmentItemDto

/**
 * Показывает ≤ threshold чипов.
 * Если элементов > threshold — показывает первые `threshold` + кликабельный
 * чип «+N ▼» (primary-цвет, как в CollapsibleSessionIds).
 * После раскрытия — все + чип «Свернуть ▲».
 *
 * Стиль «+N» и «Свернуть» — единый с CollapsibleSessionIds:
 *  - «+N» — Surface с primary-фоном, текст onPrimary;
 *  - «Свернуть» — Surface с surfaceContainerHigh, текст onSurfaceVariant.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> CollapsibleChipsList(
    items: List<T>,
    threshold: Int = 5,
    chipContent: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return

    var expanded by remember(items) { mutableStateOf(false) }
    val shouldCollapse = items.size > threshold
    val visibleItems = if (!shouldCollapse || expanded) items else items.take(threshold)
    val hiddenCount = items.size - threshold

    Column(
        modifier = Modifier.animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            visibleItems.forEach { item -> chipContent(item) }

            if (shouldCollapse && !expanded) {
                // «+N ▼» — primary-цвет, кликабельный
                ExpandMoreChip(
                    hiddenCount = hiddenCount,
                    onClick = { expanded = true },
                )
            } else if (shouldCollapse && expanded) {
                // «Свернуть ▲»
                CollapseChip(
                    onClick = { expanded = false },
                )
            }
        }
    }
}

/**
 * Чип «+N ▼» — primary-цвет. Единый для всех Collapsible*.
 */
@Composable
private fun ExpandMoreChip(
    hiddenCount: Int,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "+$hiddenCount",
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
}

/**
 * Чип «Свернуть ▲» — surfaceContainerHigh.
 */
@Composable
private fun CollapseChip(
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.ExpandLess,
                contentDescription = "Свернуть",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "Свернуть",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview
@Composable
fun CollapsibleChipsListPreview() {
    CollapsibleChipsList(
        items = listOf(
            DepartmentItemDto(code = "RU01450099", name = "Департамент технического обслуживания", shortname = "M&U", display = "M&U"),
            DepartmentItemDto(code = "RU01450002", name = "Служба главного энергетика", shortname = "UTL", display = "UTL"),
            DepartmentItemDto(code = "RU01450009", name = "Отдел по эксплуатации зданий", shortname = "FAC", display = "FAC"),
            DepartmentItemDto(code = "RU01550098", name = "Цех штамповки", shortname = "STAMP", display = "STAMP"),
            DepartmentItemDto(code = "RU01150002", name = "Административный отдел", shortname = "GA", display = "GA"),
            DepartmentItemDto(code = "RU01450004", name = "Отдел охраны труда", shortname = "HSE", display = "HSE"),
            DepartmentItemDto(code = "RU01450001", name = null, shortname = null, display = "RU01450001"),
            DepartmentItemDto(code = "RU01250099", name = null, shortname = null, display = "RU01250099"),
            DepartmentItemDto(code = "RU01400001", name = "Отдел обеспечения качества", shortname = "QA", display = "QA"),
        ),
        threshold = 5,
        chipContent = { dept -> DepartmentChip(dept) },
    )
}