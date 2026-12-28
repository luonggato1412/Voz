package com.vozreader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vozreader.domain.model.Pagination
import com.vozreader.ui.theme.LocalVozColors

/**
 * Compact VOZ Navy pagination strip attached directly beneath the TopAppBar (`|<  <  [ 1 / 1747 ]  >  >|`),
 * matching the classic vozFApp NEXT two-tier header layout.
 */
@Composable
fun NavyPaginationStrip(
    pagination: Pagination,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    allowDirectJump: Boolean = true,
) {
    val vozColors = LocalVozColors.current
    var showJumpDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = vozColors.headerBg,
        contentColor = vozColors.onHeader,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = vozColors.onHeader.copy(alpha = 0.12f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { onSelectPage(1) },
                    enabled = allowDirectJump && pagination.currentPage > 1,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FirstPage,
                        contentDescription = "Trang đầu",
                        tint = vozColors.onHeader.copy(
                            alpha = if (allowDirectJump && pagination.currentPage > 1) 1f else 0.35f,
                        ),
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = { onSelectPage((pagination.currentPage - 1).coerceAtLeast(1)) },
                    enabled = pagination.hasPrev,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                        contentDescription = "Trang trước",
                        tint = vozColors.onHeader.copy(alpha = if (pagination.hasPrev) 1f else 0.35f),
                        modifier = Modifier.size(20.dp),
                    )
                }

                Surface(
                    color = vozColors.headerDarkPill,
                    contentColor = vozColors.onHeader,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(enabled = allowDirectJump && pagination.totalPages > 1) {
                            showJumpDialog = true
                        },
                ) {
                    Text(
                        text = "${pagination.currentPage} / ${pagination.totalPages}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 5.dp),
                    )
                }

                IconButton(
                    onClick = { onSelectPage((pagination.currentPage + 1).coerceAtMost(pagination.totalPages)) },
                    enabled = pagination.hasNext,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                        contentDescription = "Trang sau",
                        tint = vozColors.onHeader.copy(alpha = if (pagination.hasNext) 1f else 0.35f),
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = { onSelectPage(pagination.totalPages) },
                    enabled = allowDirectJump && pagination.currentPage < pagination.totalPages,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.LastPage,
                        contentDescription = "Trang cuối",
                        tint = vozColors.onHeader.copy(
                            alpha = if (allowDirectJump && pagination.currentPage < pagination.totalPages) 1f else 0.35f,
                        ),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    if (showJumpDialog) {
        PageJumpDialog(
            currentPage = pagination.currentPage,
            totalPages = pagination.totalPages,
            onDismiss = { showJumpDialog = false },
            onConfirm = { page ->
                showJumpDialog = false
                onSelectPage(page)
            },
        )
    }
}

@Composable
fun PaginationBar(
    pagination: Pagination,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    allowDirectJump: Boolean = true,
) {
    var showJumpDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (allowDirectJump) {
                        IconButton(
                            onClick = { onSelectPage(1) },
                            enabled = pagination.currentPage > 1,
                        ) {
                            Icon(Icons.Filled.FirstPage, contentDescription = "Trang đầu")
                        }
                    }
                    IconButton(
                        onClick = { onSelectPage((pagination.currentPage - 1).coerceAtLeast(1)) },
                        enabled = pagination.hasPrev,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Trang trước")
                    }
                }

                FilledTonalButton(
                    onClick = { if (allowDirectJump && pagination.totalPages > 1) showJumpDialog = true },
                    enabled = allowDirectJump && pagination.totalPages > 1,
                ) {
                    Text("Trang ${pagination.currentPage} / ${pagination.totalPages}")
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onSelectPage((pagination.currentPage + 1).coerceAtMost(pagination.totalPages)) },
                        enabled = pagination.hasNext,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Trang sau")
                    }
                    if (allowDirectJump) {
                        IconButton(
                            onClick = { onSelectPage(pagination.totalPages) },
                            enabled = pagination.currentPage < pagination.totalPages,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.LastPage, contentDescription = "Trang cuối")
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        PageJumpDialog(
            currentPage = pagination.currentPage,
            totalPages = pagination.totalPages,
            onDismiss = { showJumpDialog = false },
            onConfirm = { page ->
                showJumpDialog = false
                onSelectPage(page)
            },
        )
    }
}

@Composable
fun PageJumpDialog(
    currentPage: Int,
    totalPages: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var input by remember(currentPage) { mutableStateOf(currentPage.toString()) }
    val parsedPage = input.trim().toIntOrNull()
    val isValid = parsedPage != null && parsedPage in 1..totalPages

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đi tới trang") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Nhập số trang từ 1 đến $totalPages:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { value -> input = value.filter { it.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = input.isNotEmpty() && !isValid,
                    label = { Text("Số trang") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onConfirm(1) }) { Text("Đầu (1)") }
                    TextButton(onClick = { onConfirm(totalPages) }) { Text("Cuối ($totalPages)") }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { parsedPage?.let(onConfirm) },
                enabled = isValid,
            ) {
                Text("Đi tới")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        },
    )
}
