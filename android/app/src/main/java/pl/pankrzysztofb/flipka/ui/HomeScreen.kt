package pl.pankrzysztofb.flipka.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.pankrzysztofb.flipka.domain.SrsEngine
import pl.pankrzysztofb.flipka.ui.components.FlipkaPill
import pl.pankrzysztofb.flipka.ui.components.FlipkaProgressBar
import pl.pankrzysztofb.flipka.ui.components.PillTone
import pl.pankrzysztofb.flipka.ui.theme.FlipkaColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: FlipkaUiState,
    onOpenDeck: (String) -> Unit,
    onOpenCatalog: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpdateDeck: (String) -> Unit,
    onUninstallDeck: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    Scaffold(
        containerColor = FlipkaColors.BgBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FlipkaColors.BgBase,
                    titleContentColor = FlipkaColors.TextPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "⚡", fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Flipka",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                                color = FlipkaColors.TextPrimary
                            )
                            Text(
                                text = "Moje talie offline",
                                fontSize = 12.sp,
                                color = FlipkaColors.Muted
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Ustawienia",
                            tint = FlipkaColors.TextSecondary
                        )
                    }
                    IconButton(onClick = onOpenCatalog) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Dodaj talię",
                            tint = FlipkaColors.AccentBright
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenCatalog,
                containerColor = FlipkaColors.Accent,
                contentColor = Color(0xFF1A1400),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = "Dodaj talię")
            }
        }
    ) { innerPadding ->
        if (state.isInitialLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = FlipkaColors.Accent)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.preferences.notificationsEnabled && !state.hasNotificationPermission) {
                item(key = "notif-permission-banner") {
                    NotificationPermissionBanner(onRequest = onRequestNotificationPermission)
                }
            }

            if (state.homeDecks.isEmpty()) {
                item(key = "empty-home") {
                    EmptyHomeCard(onOpenCatalog = onOpenCatalog)
                }
            } else {
                item(key = "home-summary") {
                    HomeSummaryStrip(
                        deckCount = state.homeDecks.size,
                        dailyNewLimit = state.preferences.dailyNewLimit,
                        totalDueAll = state.totalDueAll,
                        totalCardsAll = state.totalCardsAll
                    )
                }

                items(state.homeDecks, key = { it.record.id }) { item ->
                    InstalledDeckCard(
                        item = item,
                        onOpen = { onOpenDeck(item.record.id) },
                        onUpdate = { onUpdateDeck(item.record.id) },
                        onUninstall = { onUninstallDeck(item.record.id) }
                    )
                }

                item(key = "add-more-tile") {
                    OutlinedButton(
                        onClick = onOpenCatalog,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, FlipkaColors.BorderStrong)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = FlipkaColors.AccentBright
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Dodaj kolejną talię z katalogu online",
                            color = FlipkaColors.TextSecondary,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionBanner(onRequest: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FlipkaColors.AccentBg,
        border = BorderStroke(1.dp, FlipkaColors.AccentBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = FlipkaColors.AccentBright,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Włącz powiadomienia o fiszkach",
                    color = FlipkaColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = "Flipka wyświetli kropkę na ikonie i przypomnienie, dopóki masz fiszki na dziś.",
                    color = FlipkaColors.TextSecondary,
                    fontSize = 12.5.sp
                )
            }
            Button(
                onClick = onRequest,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlipkaColors.Accent,
                    contentColor = Color(0xFF1A1400)
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Zezwól", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun HomeSummaryStrip(
    deckCount: Int,
    dailyNewLimit: Int,
    totalDueAll: Int,
    totalCardsAll: Int
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FlipkaColors.BgElevated,
        border = BorderStroke(1.dp, FlipkaColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                val limitTag = if (dailyNewLimit > 0) " • limit: $dailyNewLimit/dzień" else ""
                Text(
                    text = "Zainstalowane: ${SrsEngine.pluralPl(deckCount, "talia", "talie", "talii")}$limitTag",
                    color = FlipkaColors.Muted,
                    fontSize = 12.5.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (totalDueAll > 0) {
                        "Do nauki dziś: $totalDueAll / $totalCardsAll"
                    } else {
                        "✓ Wszystko zrobione na dziś ($totalCardsAll)"
                    },
                    color = if (totalDueAll > 0) FlipkaColors.AccentSoft else FlipkaColors.EmeraldSoft,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledDeckCard(
    item: HomeDeckUiItem,
    onOpen: () -> Unit,
    onUpdate: () -> Unit,
    onUninstall: () -> Unit
) {
    val deck = item.record.deck
    val total = item.totalCards
    val dueToday = item.summary.dueCount
    val mastered = item.summary.masteredCount
    val pct = if (total > 0) (mastered * 100) / total else 0
    val progressFloat = if (total > 0) mastered.toFloat() / total.toFloat() else 0f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = FlipkaColors.BgCard,
        border = BorderStroke(1.dp, FlipkaColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = deck.emoji ?: "🃏",
                    fontSize = 28.sp,
                    modifier = Modifier.padding(end = 12.dp, top = 2.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deck.title.ifBlank { deck.id },
                        color = FlipkaColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!deck.subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = deck.subtitle,
                            color = FlipkaColors.Muted,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onUpdate,
                        enabled = !item.isBusy,
                        modifier = Modifier.size(36.dp)
                    ) {
                        if (item.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = FlipkaColors.Accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Aktualizuj talię",
                                tint = FlipkaColors.Muted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onUninstall,
                        enabled = !item.isBusy,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Usuń talię",
                            tint = FlipkaColors.RoseSoft,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlipkaPill(
                    text = SrsEngine.pluralPl(total, "fiszka", "fiszki", "fiszek"),
                    tone = PillTone.SLATE
                )
                if (!deck.lang.isNullOrBlank()) {
                    FlipkaPill(
                        text = deck.lang.uppercase(Locale.ROOT),
                        tone = PillTone.SKY
                    )
                }
                if (dueToday == 0 && total > 0) {
                    FlipkaPill(
                        text = if (item.summary.limitReached) "✓ Limit dzienny ukończony" else "✓ Wszystko na dziś",
                        tone = PillTone.EMERALD
                    )
                } else {
                    FlipkaPill(
                        text = "Do nauki dziś: $dueToday",
                        tone = PillTone.ACCENT
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Utrwalone: $mastered / $total",
                    color = FlipkaColors.TextSecondary,
                    fontSize = 12.5.sp
                )
                Text(
                    text = "$pct%",
                    color = FlipkaColors.Muted,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlipkaProgressBar(progress = progressFloat)
        }
    }
}

@Composable
private fun EmptyHomeCard(onOpenCatalog: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = FlipkaColors.BgCard,
        border = BorderStroke(1.dp, FlipkaColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = "🃏", fontSize = 44.sp)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Nie masz jeszcze żadnej talii",
                style = MaterialTheme.typography.titleLarge,
                color = FlipkaColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Pobierz pierwszą talię z GitHub Pages. Po instalacji wszystkie fiszki i głos działają w 100% offline.",
                color = FlipkaColors.Muted,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onOpenCatalog,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlipkaColors.Accent,
                    contentColor = Color(0xFF1A1400)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Przeglądaj katalog talii", fontWeight = FontWeight.Bold)
            }
        }
    }
}
