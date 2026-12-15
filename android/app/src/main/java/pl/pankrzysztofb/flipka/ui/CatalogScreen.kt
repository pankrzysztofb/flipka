package pl.pankrzysztofb.flipka.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.pankrzysztofb.flipka.data.model.CatalogDeckMeta
import pl.pankrzysztofb.flipka.domain.SrsEngine
import pl.pankrzysztofb.flipka.ui.components.FlipkaPill
import pl.pankrzysztofb.flipka.ui.components.PillTone
import pl.pankrzysztofb.flipka.ui.theme.FlipkaColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    state: FlipkaUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onInstall: (CatalogDeckMeta) -> Unit,
    onUpdate: (CatalogDeckMeta) -> Unit,
    onOpenDeck: (String) -> Unit,
    onUninstallDeck: (String) -> Unit
) {
    val installedById = state.homeDecks.associateBy { it.record.id }
    val q = state.catalogSearch.trim().lowercase(Locale.ROOT)
    val filtered = state.catalogDecks.filter { meta ->
        if (q.isEmpty()) true else {
            val hay = "${meta.title} ${meta.subtitle.orEmpty()} ${meta.lang.orEmpty()} ${meta.tags.joinToString(" ")}".lowercase(Locale.ROOT)
            q in hay
        }
    }

    Scaffold(
        containerColor = FlipkaColors.BgBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FlipkaColors.BgBase,
                    titleContentColor = FlipkaColors.TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Wstecz",
                            tint = FlipkaColors.TextPrimary
                        )
                    }
                },
                title = {
                    Column {
                        Text("Katalog talii", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            text = "Pobierane z GitHub Pages",
                            color = FlipkaColors.Muted,
                            fontSize = 12.sp
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !state.catalogLoading) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Odśwież katalog",
                            tint = FlipkaColors.TextSecondary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = state.catalogSearch,
                onValueChange = onSearchChange,
                placeholder = { Text("Szukaj talii…", color = FlipkaColors.Muted) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = FlipkaColors.Muted
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = FlipkaColors.BgInput,
                    unfocusedContainerColor = FlipkaColors.BgInput,
                    focusedBorderColor = FlipkaColors.Accent,
                    unfocusedBorderColor = FlipkaColors.Border,
                    focusedTextColor = FlipkaColors.TextPrimary,
                    unfocusedTextColor = FlipkaColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )

            when {
                state.catalogLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = FlipkaColors.Accent)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Pobieranie katalogu talii…", color = FlipkaColors.Muted)
                        }
                    }
                }

                state.catalogError != null -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = FlipkaColors.BgCard,
                        border = BorderStroke(1.dp, FlipkaColors.RoseBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("📡", fontSize = 36.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.catalogError,
                                color = FlipkaColors.TextSecondary,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onRefresh,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FlipkaColors.Accent,
                                    contentColor = Color(0xFF1A1400)
                                )
                            ) {
                                Text("Spróbuj ponownie", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                filtered.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Brak talii pasujących do wyszukiwania.",
                            color = FlipkaColors.Muted
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }) { meta ->
                            val installed = installedById[meta.id]
                            val isBusy = meta.id in state.busyDeckIds
                            CatalogDeckCard(
                                meta = meta,
                                isInstalled = installed != null,
                                installedCardCount = installed?.totalCards,
                                isBusy = isBusy,
                                onInstall = { onInstall(meta) },
                                onUpdate = { onUpdate(meta) },
                                onOpen = { onOpenDeck(meta.id) },
                                onUninstall = { onUninstallDeck(meta.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogDeckCard(
    meta: CatalogDeckMeta,
    isInstalled: Boolean,
    installedCardCount: Int?,
    isBusy: Boolean,
    onInstall: () -> Unit,
    onUpdate: () -> Unit,
    onOpen: () -> Unit,
    onUninstall: () -> Unit
) {
    val cardCount = meta.cardCount ?: installedCardCount

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = FlipkaColors.BgCard,
        border = BorderStroke(1.dp, FlipkaColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = meta.emoji ?: "🃏",
                    fontSize = 28.sp,
                    modifier = Modifier.padding(end = 12.dp, top = 2.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = meta.title.ifBlank { meta.id },
                            color = FlipkaColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.5.sp,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isInstalled) {
                            FlipkaPill(text = "✓ Zainstalowana", tone = PillTone.EMERALD)
                        }
                    }
                    if (!meta.subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = meta.subtitle,
                            color = FlipkaColors.Muted,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (cardCount != null) {
                            FlipkaPill(
                                text = SrsEngine.pluralPl(cardCount, "fiszka", "fiszki", "fiszek"),
                                tone = PillTone.SLATE
                            )
                        }
                        if (!meta.lang.isNullOrBlank()) {
                            FlipkaPill(
                                text = meta.lang.uppercase(Locale.ROOT),
                                tone = PillTone.SKY
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isInstalled) {
                    Button(
                        onClick = onOpen,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FlipkaColors.Accent,
                            contentColor = Color(0xFF1A1400)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("Otwórz", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onUpdate,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FlipkaColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = FlipkaColors.Accent
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (isBusy) "Aktualizuję…" else "↻ Aktualizuj",
                            color = FlipkaColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onUninstall,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, FlipkaColors.RoseBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Usuń", color = FlipkaColors.RoseSoft)
                    }
                } else {
                    Button(
                        onClick = onInstall,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FlipkaColors.Accent,
                            contentColor = Color(0xFF1A1400)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF1A1400)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pobieranie…", fontWeight = FontWeight.Bold)
                        } else {
                            Text("↓ Zainstaluj", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
