package com.anas.datmatcher.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anas.datmatcher.core.util.DateUtils

/**
 * Standard Data Grid View Component for Excel spreadsheets and Audit tables.
 * Formats dates properly, supports horizontal scrolling, zebra rows, and RTL layout.
 */
@Composable
fun DataGridViewComponent(
    columns: List<String>,
    rows: List<List<String>>,
    modifier: Modifier = Modifier,
    columnWidth: Dp = 150.dp,
    showRowNumbers: Boolean = true,
    highlightBadgeColumnIndex: Int? = null,
    onRowClick: ((rowIndex: Int, row: List<String>) -> Unit)? = null
) {
    val displayCols = if (columns.isNotEmpty()) columns else listOf("العمود 1")
    val horizontalScrollState = rememberScrollState()

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScrollState)
        ) {
            // Header Row (Sticky top)
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showRowNumbers) {
                    Text(
                        text = "#",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(48.dp)
                    )
                }

                displayCols.forEachIndexed { idx, colName ->
                    val colLetter = getColumnLetter(idx)
                    Column(
                        modifier = Modifier
                            .width(columnWidth)
                            .padding(horizontal = 6.dp)
                    ) {
                        Text(
                            text = colLetter,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                        Text(
                            text = colName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Data Rows
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                if (rows.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "لا توجد سجلات لعرضها في الجدول",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    itemsIndexed(rows) { rowIndex, rowCells ->
                        val isEven = rowIndex % 2 == 0
                        val rowBg = if (isEven) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

                        Row(
                            modifier = Modifier
                                .background(rowBg)
                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                .then(
                                    if (onRowClick != null) {
                                        Modifier.clickable { onRowClick(rowIndex, rowCells) }
                                    } else Modifier
                                )
                                .padding(vertical = 9.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showRowNumbers) {
                                Text(
                                    text = "${rowIndex + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(48.dp)
                                )
                            }

                            displayCols.forEachIndexed { colIdx, colName ->
                                val rawValue = rowCells.getOrNull(colIdx) ?: ""
                                val normalizedValue = DateUtils.normalizeDateString(rawValue, colName)

                                Box(
                                    modifier = Modifier
                                        .width(columnWidth)
                                        .padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (highlightBadgeColumnIndex == colIdx && normalizedValue.isNotBlank()) {
                                        MatchBadgeView(text = normalizedValue)
                                    } else {
                                        Text(
                                            text = normalizedValue.ifBlank { "—" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (normalizedValue.isBlank()) MaterialTheme.colorScheme.outline.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchBadgeView(text: String) {
    val (bg, fg) = when {
        text.contains("تامة") || text.contains("تام") || text.contains("100") -> Pair(
            Color(0xFFE8F5E9), Color(0xFF2E7D32)
        )
        text.contains("قوي") || text.contains("جزئي") || text.contains("جزئية") -> Pair(
            Color(0xFFE3F2FD), Color(0xFF1565C0)
        )
        text.contains("غير مطابق") || text.contains("لا يوجد") -> Pair(
            Color(0xFFFFEBEE), Color(0xFFC62828)
        )
        text.contains("متعدد") || text.contains("متشابه") -> Pair(
            Color(0xFFFFF3E0), Color(0xFFEF6C00)
        )
        else -> Pair(
            MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer
        )
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private fun getColumnLetter(index: Int): String {
    var num = index
    val sb = StringBuilder()
    while (num >= 0) {
        sb.append(('A'.code + (num % 26)).toChar())
        num = (num / 26) - 1
    }
    return sb.reverse().toString()
}

