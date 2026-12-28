package com.vozreader.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vozreader.BuildConfig
import com.vozreader.domain.model.Visitor
import com.vozreader.ui.theme.LocalVozColors

@Composable
fun VozNavigationDrawerContent(
    visitor: Visitor,
    onSelectHome: () -> Unit,
    onSelectWhatsNew: () -> Unit,
    onOpenQuickJump: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenConversations: () -> Unit,
    onOpenAuth: () -> Unit,
    onLogout: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIgnoreList: () -> Unit,
    onCheckUpdate: () -> Unit = {},
    hasUpdateAvailable: Boolean = false,
) {
    val vozColors = LocalVozColors.current
    var accountMenuExpanded by remember { mutableStateOf(false) }

    ModalDrawerSheet(
        modifier = Modifier.width(300.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        // Navy Account Header (matching vozFApp NEXT)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(vozColors.headerBg)
                .statusBarsPadding()
                .clickable { accountMenuExpanded = !accountMenuExpanded }
                .padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (visitor.isLoggedIn) {
                    UserAvatar(
                        username = visitor.username ?: "V",
                        avatarUrl = visitor.avatarUrl,
                        sizeDp = 50,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(vozColors.headerDarkPill),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = "Khách",
                            tint = vozColors.onHeader.copy(alpha = 0.85f),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (visitor.isLoggedIn && !visitor.username.isNullOrBlank()) {
                            visitor.username
                        } else {
                            "Khách"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = vozColors.onHeader,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (visitor.isLoggedIn) {
                            "ID #${visitor.userId ?: "---"}"
                        } else {
                            "ヽ(⌐■_■)ノ♪♬"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = vozColors.onHeader.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Icon(
                    imageVector = if (accountMenuExpanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                    contentDescription = "Tài khoản",
                    tint = vozColors.onHeader,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            AnimatedVisibility(visible = accountMenuExpanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (visitor.isLoggedIn) {
                        DrawerMenuRow(
                            icon = Icons.Filled.AccountCircle,
                            label = "Quản lý tài khoản",
                            onClick = onOpenAuth,
                        )
                        DrawerMenuRow(
                            icon = Icons.AutoMirrored.Filled.Logout,
                            label = "Đăng xuất",
                            onClick = onLogout,
                        )
                    } else {
                        DrawerMenuRow(
                            icon = Icons.AutoMirrored.Filled.Login,
                            label = "Đăng nhập / 2FA",
                            onClick = onOpenAuth,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // Group 1: Main browsing
            DrawerMenuRow(
                icon = Icons.Filled.Home,
                label = "Trang chủ",
                onClick = onSelectHome,
            )
            DrawerMenuRow(
                icon = Icons.Filled.Whatshot,
                label = "Bài mới",
                onClick = onSelectWhatsNew,
            )
            DrawerMenuRow(
                icon = Icons.Filled.Search,
                label = "Tìm kiếm",
                onClick = onOpenSearch,
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Group 2: Navigation & User Data
            DrawerMenuRow(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = "Chuyển đến",
                onClick = onOpenQuickJump,
            )
            DrawerMenuRow(
                icon = Icons.Filled.Bookmark,
                label = "Đánh dấu (Bookmark)",
                onClick = onOpenBookmarks,
            )
            DrawerMenuRow(
                icon = Icons.Filled.History,
                label = "Lịch sử",
                onClick = onOpenHistory,
            )
            DrawerMenuRow(
                icon = Icons.Filled.Notifications,
                label = "Thông báo",
                badgeCount = visitor.alertsUnread,
                onClick = onOpenAlerts,
            )
            DrawerMenuRow(
                icon = Icons.Filled.Email,
                label = "Hộp thư",
                badgeCount = visitor.conversationsUnread,
                onClick = onOpenConversations,
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Group 3: Settings, Filters & Updates
            DrawerMenuRow(
                icon = Icons.Filled.Settings,
                label = "Cài đặt",
                onClick = onOpenSettings,
            )
            DrawerMenuRow(
                icon = Icons.Filled.Block,
                label = "Danh sách chặn",
                onClick = onOpenIgnoreList,
            )
            DrawerMenuRow(
                icon = Icons.Filled.SystemUpdate,
                label = "Cập nhật ứng dụng",
                badgeText = if (hasUpdateAvailable) "MỚI" else "v${BuildConfig.VERSION_NAME}",
                badgeHighlighted = hasUpdateAvailable,
                onClick = onCheckUpdate,
            )
        }
    }
}

@Composable
private fun DrawerMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    badgeCount: Int = 0,
    badgeText: String? = null,
    badgeHighlighted: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        when {
            badgeCount > 0 -> {
                BadgePill(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = Color.White,
                )
            }
            !badgeText.isNullOrBlank() -> {
                BadgePill(
                    text = badgeText,
                    containerColor = if (badgeHighlighted) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (badgeHighlighted) {
                        Color.White
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}
