package com.sportmatch.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.sportmatch.domain.model.User
import com.sportmatch.ui.screen.Screen
import com.sportmatch.ui.theme.SportMatchColors

@Composable
fun PrototypeTopBar(
    route: String?,
    user: User?,
    creationFee: String? = null,
    actionLabel: String?,
    onRoleClick: () -> Unit,
    onAction: () -> Unit,
    unreadNotificationCount: Int = 0,
    onNotificationsClick: () -> Unit = {}
) {
    val regionName = Locale.getDefault().displayCountry.ifBlank { "Регион не указан" }
    val title = when (route) {
        Screen.GAMES -> "Доступные игры"
        Screen.CHAMPIONSHIP -> "Чемпионат"
        Screen.RATING -> "Рейтинг игроков"
        Screen.MY_GAMES -> "Мои игры"
        Screen.PROFILE -> "Профиль"
        else -> "SportMatch"
    }
    val subtitle = when (route) {
        Screen.GAMES -> if (user?.isOwner == true) {
            "$regionName • Режим владельца площадки"
        } else {
            creationFee?.let {
                "$regionName • Создание игры: $it"
            } ?: "$regionName • Бронирование площадок и турниров"
        }
        Screen.CHAMPIONSHIP -> "Таблица, матчи и плей-офф"
        Screen.RATING -> "$regionName • Лидеры и автобаланс составов"
        Screen.MY_GAMES -> "Ваши записи и созданные игры"
        Screen.PROFILE -> if (user == null) {
            "Войдите в аккаунт"
        } else {
            "Сессия сохранена на устройстве"
        }
        else -> ""
    }

    Surface(
        modifier = Modifier.statusBarsPadding(),
        color = SportMatchColors.Card,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.linearGradient(listOf(SportMatchColors.Emerald, SportMatchColors.EmeraldDark))),
                contentAlignment = Alignment.Center
            ) {
                Text("SM", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        title,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (user != null) {
                        Text(
                            if (user.isOwner) "Владелец" else "Игрок",
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (user.isOwner) Color(0xFFE7F8F0) else Color(0xFFFFF3D6))
                                .clickable(onClick = onRoleClick)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            color = if (user.isOwner) SportMatchColors.EmeraldDark else Color(0xFF92400E),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    subtitle,
                    color = SportMatchColors.Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (actionLabel != null) {
                Button(
                    onClick = onAction,
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SportMatchColors.Emerald)
                ) {
                    Text(actionLabel, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                }
            }
            if (user != null) {
                IconButton(onClick = onNotificationsClick) {
                    BadgedBox(
                        badge = {
                            if (unreadNotificationCount > 0) {
                                Badge {
                                    Text(
                                        unreadNotificationCount.coerceAtMost(99).toString(),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            Icons.Filled.Notifications,
                            contentDescription = "Уведомления"
                        )
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun PrototypeNavigationBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit
) {
    val items = listOf(
        Triple(Screen.GAMES, "Игры", Icons.Filled.SportsSoccer),
        Triple(Screen.CHAMPIONSHIP, "Чемпионат", Icons.Filled.EmojiEvents),
        Triple(Screen.RATING, "Рейтинг", Icons.Filled.Star),
        Triple(Screen.MY_GAMES, "Мои игры", Icons.Filled.Event),
        Triple(Screen.PROFILE, "Профиль", Icons.Filled.Person)
    )

    NavigationBar(containerColor = SportMatchColors.Card, tonalElevation = 2.dp) {
        items.forEach { (route, label, icon) ->
            val selected = currentRoute == route
            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onNavigate(route) },
                icon = {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) Color(0xFFE7F8F0) else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            modifier = Modifier.size(18.dp),
                            tint = if (selected) SportMatchColors.Emerald else SportMatchColors.Muted
                        )
                    }
                },
                label = {
                    Text(
                        label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SportMatchColors.Emerald,
                    selectedTextColor = SportMatchColors.Emerald,
                    unselectedIconColor = SportMatchColors.Muted,
                    unselectedTextColor = SportMatchColors.Muted,
                    indicatorColor = Color.Transparent
                )
            )
        }
    }
}
