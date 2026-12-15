package pl.pankrzysztofb.flipka.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.pankrzysztofb.flipka.data.model.Card
import pl.pankrzysztofb.flipka.data.model.Deck
import pl.pankrzysztofb.flipka.domain.Rating
import pl.pankrzysztofb.flipka.domain.SrsBadgeKind
import pl.pankrzysztofb.flipka.domain.SrsEngine
import pl.pankrzysztofb.flipka.ui.components.FlipkaPill
import pl.pankrzysztofb.flipka.ui.components.FlipkaProgressBar
import pl.pankrzysztofb.flipka.ui.components.PillTone
import pl.pankrzysztofb.flipka.ui.theme.FlipkaColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyScreen(
    state: FlipkaUiState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFilters: () -> Unit,
    onToggleVoice: () -> Unit,
    onSelectTab: (StudyTab) -> Unit,
    onToggleOnlyDue: (Boolean) -> Unit,
    onSearchChange: (String) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onCategoryChange: (String) -> Unit,
    onGroupChange: (String?) -> Unit,
    onGroupModeChange: (GroupFilterMode) -> Unit,
    onClearFilters: () -> Unit,
    onRequestResetProgress: () -> Unit,
    onSelectVoice: (String) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onAutoplayChange: (Boolean) -> Unit,
    onFlipCard: () -> Unit,
    onPrevCard: () -> Unit,
    onNextCard: () -> Unit,
    onRateCard: (Rating) -> Unit,
    onSpeakCard: (Card, Boolean) -> Unit,
    onAddBonusNewCards: () -> Unit,
    onOpenCardFromList: (Int) -> Unit,
    onToggleCardKnown: (Card) -> Unit
) {
    val deck = state.activeDeck ?: return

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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = deck.emoji ?: "🃏",
                            fontSize = 20.sp,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Column {
                            Text(
                                text = deck.title.ifBlank { deck.id },
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = deck.subtitle ?: SrsEngine.pluralPl(deck.cards.size, "fiszka", "fiszki", "fiszek"),
                                fontSize = 11.5.sp,
                                color = FlipkaColors.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFilters) {
                        BadgedBox(
                            badge = {
                                if (state.activeFiltersCount > 0) {
                                    Badge(
                                        containerColor = FlipkaColors.Accent,
                                        contentColor = Color(0xFF1A1400)
                                    ) {
                                        Text(state.activeFiltersCount.toString())
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "Filtry",
                                tint = if (state.filtersOpen) FlipkaColors.AccentBright else FlipkaColors.TextSecondary
                            )
                        }
                    }
                    if (deck.tts) {
                        IconButton(onClick = onToggleVoice) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Ustawienia głosu",
                                tint = if (state.voiceOpen) FlipkaColors.AccentBright else FlipkaColors.TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Ustawienia",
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
            StudyTabsBar(
                selectedTab = state.studyTab,
                visibleCount = state.visibleCards.size,
                onSelectTab = onSelectTab
            )

            Spacer(modifier = Modifier.height(10.dp))

            StudyProgressStrip(
                state = state,
                onToggleOnlyDue = onToggleOnlyDue
            )

            AnimatedVisibility(visible = state.voiceOpen && deck.tts) {
                VoiceDrawerPanel(
                    state = state,
                    deck = deck,
                    onSelectVoice = onSelectVoice,
                    onRateChange = onSpeechRateChange,
                    onAutoplayChange = onAutoplayChange
                )
            }

            AnimatedVisibility(visible = state.filtersOpen) {
                FiltersDrawerPanel(
                    state = state,
                    deck = deck,
                    onSearchChange = onSearchChange,
                    onSortChange = onSortChange,
                    onCategoryChange = onCategoryChange,
                    onGroupChange = onGroupChange,
                    onGroupModeChange = onGroupModeChange,
                    onClearFilters = onClearFilters,
                    onRequestResetProgress = onRequestResetProgress
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (state.studyTab == StudyTab.FLASHCARDS) {
                FlashcardsView(
                    state = state,
                    deck = deck,
                    onFlipCard = onFlipCard,
                    onPrevCard = onPrevCard,
                    onNextCard = onNextCard,
                    onRateCard = onRateCard,
                    onSpeakCard = onSpeakCard,
                    onAddBonusNewCards = onAddBonusNewCards,
                    onShowAllCards = { onToggleOnlyDue(false) },
                    onClearFilters = onClearFilters
                )
            } else {
                CardListView(
                    state = state,
                    deck = deck,
                    onOpenCard = onOpenCardFromList,
                    onSpeakCard = onSpeakCard,
                    onToggleKnown = onToggleCardKnown
                )
            }
        }
    }
}

@Composable
private fun StudyTabsBar(
    selectedTab: StudyTab,
    visibleCount: Int,
    onSelectTab: (StudyTab) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = FlipkaColors.BgElevated,
        border = BorderStroke(1.dp, FlipkaColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(4.dp)) {
            TabButton(
                label = "Fiszki",
                selected = selectedTab == StudyTab.FLASHCARDS,
                onClick = { onSelectTab(StudyTab.FLASHCARDS) },
                modifier = Modifier.weight(1f)
            )
            TabButton(
                label = "Lista ($visibleCount)",
                selected = selectedTab == StudyTab.LIST,
                onClick = { onSelectTab(StudyTab.LIST) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) FlipkaColors.BgCardHighlight else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, FlipkaColors.BorderStrong) else null,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) FlipkaColors.TextPrimary else FlipkaColors.Muted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun StudyProgressStrip(
    state: FlipkaUiState,
    onToggleOnlyDue: (Boolean) -> Unit
) {
    val summary = state.studySummary
    val totalBase = state.baseFilteredCards.size
    val dueToday = summary?.dueCount ?: 0
    val mastered = summary?.masteredCount ?: 0
    val progress = if (totalBase > 0) mastered.toFloat() / totalBase.toFloat() else 0f

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = FlipkaColors.BgElevated,
        border = BorderStroke(1.dp, FlipkaColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Na dziś: $dueToday",
                            color = if (dueToday > 0) FlipkaColors.AccentSoft else FlipkaColors.EmeraldSoft,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        if (summary != null && summary.effectiveLimit > 0) {
                            Text(
                                text = "• Nowe: ${summary.usedNewToday}/${summary.effectiveLimit}",
                                color = FlipkaColors.Muted,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Text(
                        text = "Utrwalone: $mastered / $totalBase",
                        color = FlipkaColors.Muted,
                        fontSize = 12.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Tylko na dziś",
                        color = FlipkaColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = state.onlyDue,
                        onCheckedChange = onToggleOnlyDue,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1A1400),
                            checkedTrackColor = FlipkaColors.Accent
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlipkaProgressBar(progress = progress)
        }
    }
}

@Composable
private fun VoiceDrawerPanel(
    state: FlipkaUiState,
    deck: Deck,
    onSelectVoice: (String) -> Unit,
    onRateChange: (Float) -> Unit,
    onAutoplayChange: (Boolean) -> Unit
) {
    var voiceMenuExpanded by remember { mutableStateOf(false) }
    val langPrefix = (deck.lang ?: "pl-PL").lowercase(Locale.ROOT).substringBefore('-')
    val selectedVoiceId = state.preferences.voicesByLang[langPrefix]
    val selectedVoiceLabel = state.availableVoices
        .firstOrNull { it.id == selectedVoiceId }?.displayName
        ?: "Domyślny syntezator (${deck.lang ?: "pl-PL"})"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FlipkaColors.BgCard,
        border = BorderStroke(1.dp, FlipkaColors.BorderStrong),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Syntezator mowy (Android TTS)",
                color = FlipkaColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )

            Box {
                OutlinedButton(
                    onClick = { voiceMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, FlipkaColors.BorderStrong)
                ) {
                    Text(
                        text = selectedVoiceLabel,
                        color = FlipkaColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                DropdownMenu(
                    expanded = voiceMenuExpanded,
                    onDismissRequest = { voiceMenuExpanded = false }
                ) {
                    if (state.availableVoices.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Domyślny głos systemowy") },
                            onClick = { voiceMenuExpanded = false }
                        )
                    } else {
                        state.availableVoices.forEach { voice ->
                            DropdownMenuItem(
                                text = { Text(voice.displayName) },
                                onClick = {
                                    voiceMenuExpanded = false
                                    onSelectVoice(voice.id)
                                }
                            )
                        }
                    }
                }
            }

            if (!state.ttsWarning.isNullOrBlank()) {
                Text(
                    text = state.ttsWarning,
                    color = FlipkaColors.AccentSoft,
                    fontSize = 12.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Tempo czytania", color = FlipkaColors.TextSecondary, fontSize = 13.sp)
                Text(
                    text = String.format(Locale.US, "%.2fx", state.preferences.rate),
                    color = FlipkaColors.AccentSoft,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
            Slider(
                value = state.preferences.rate,
                onValueChange = onRateChange,
                valueRange = 0.6f..1.2f,
                colors = SliderDefaults.colors(
                    thumbColor = FlipkaColors.Accent,
                    activeTrackColor = FlipkaColors.Accent
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Czytaj automatycznie nową fiszkę",
                    color = FlipkaColors.TextSecondary,
                    fontSize = 13.sp
                )
                Switch(
                    checked = state.preferences.autoplay,
                    onCheckedChange = onAutoplayChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF1A1400),
                        checkedTrackColor = FlipkaColors.Accent
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltersDrawerPanel(
    state: FlipkaUiState,
    deck: Deck,
    onSearchChange: (String) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onCategoryChange: (String) -> Unit,
    onGroupChange: (String?) -> Unit,
    onGroupModeChange: (GroupFilterMode) -> Unit,
    onClearFilters: () -> Unit,
    onRequestResetProgress: () -> Unit
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    val groupMeta = state.groupMeta

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FlipkaColors.BgCard,
        border = BorderStroke(1.dp, FlipkaColors.BorderStrong),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = state.studySearch,
                onValueChange = onSearchChange,
                placeholder = { Text("Szukaj w fiszkach…", color = FlipkaColors.Muted) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = FlipkaColors.Muted)
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = FlipkaColors.BgInput,
                    unfocusedContainerColor = FlipkaColors.BgInput,
                    focusedBorderColor = FlipkaColors.Accent,
                    unfocusedBorderColor = FlipkaColors.Border,
                    focusedTextColor = FlipkaColors.TextPrimary,
                    unfocusedTextColor = FlipkaColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Box {
                OutlinedButton(
                    onClick = { sortMenuOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, FlipkaColors.BorderStrong)
                ) {
                    Text(
                        text = "Sortowanie: ${state.sortOption.label}",
                        color = FlipkaColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false }
                ) {
                    SortOption.entries.forEach { opt ->
                        if (opt == SortOption.GROUP && groupMeta.values.isEmpty()) return@forEach
                        DropdownMenuItem(
                            text = { Text(opt.label) },
                            onClick = {
                                sortMenuOpen = false
                                onSortChange(opt)
                            }
                        )
                    }
                }
            }

            if (deck.categories.isNotEmpty()) {
                Text("Kategoria:", color = FlipkaColors.Muted, fontSize = 12.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val allCats = listOf("all" to "Wszystkie") + deck.categories.entries.map { it.key to it.value }
                    allCats.forEach { (key, label) ->
                        FilterChip(
                            selected = state.selectedCategory == key,
                            onClick = { onCategoryChange(key) },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FlipkaColors.SkyBg,
                                selectedLabelColor = FlipkaColors.SkySoft
                            )
                        )
                    }
                }
            }

            if (groupMeta.values.isNotEmpty()) {
                Text("${deck.groupLabel ?: "Grupy"}:", color = FlipkaColors.Muted, fontSize = 12.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = state.selectedGroup == null,
                        onClick = { onGroupChange(null) },
                        label = { Text("Wszystkie", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FlipkaColors.AccentBg,
                            selectedLabelColor = FlipkaColors.AccentSoft
                        )
                    )
                    groupMeta.values.forEach { grp ->
                        FilterChip(
                            selected = state.selectedGroup == grp,
                            onClick = { onGroupChange(grp) },
                            label = { Text(SrsEngine.formatGroupValue(deck, grp), fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FlipkaColors.AccentBg,
                                selectedLabelColor = FlipkaColors.AccentSoft
                            )
                        )
                    }
                }

                if (state.selectedGroup != null && groupMeta.supportsCumulative) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.groupMode == GroupFilterMode.UPTO,
                            onClick = { onGroupModeChange(GroupFilterMode.UPTO) },
                            label = { Text(deck.groupCumulativeLabel ?: "Do tej grupy", fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FlipkaColors.AccentBg,
                                selectedLabelColor = FlipkaColors.AccentSoft
                            )
                        )
                        FilterChip(
                            selected = state.groupMode == GroupFilterMode.EXACT,
                            onClick = { onGroupModeChange(GroupFilterMode.EXACT) },
                            label = { Text(deck.groupExactLabel ?: "Tylko ta grupa", fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FlipkaColors.AccentBg,
                                selectedLabelColor = FlipkaColors.AccentSoft
                            )
                        )
                    }
                }

                val selectedGrp = state.selectedGroup
                val title = selectedGrp?.let { deck.groupTitles[it] }
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        color = FlipkaColors.Muted,
                        fontSize = 12.sp
                    )
                }
            }

            HorizontalDivider(color = FlipkaColors.Border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onClearFilters) {
                    Text("Wyczyść filtry", color = FlipkaColors.TextSecondary)
                }
                TextButton(onClick = onRequestResetProgress) {
                    Text("Resetuj postęp", color = FlipkaColors.RoseSoft)
                }
            }
        }
    }
}

@Composable
private fun FlashcardsView(
    state: FlipkaUiState,
    deck: Deck,
    onFlipCard: () -> Unit,
    onPrevCard: () -> Unit,
    onNextCard: () -> Unit,
    onRateCard: (Rating) -> Unit,
    onSpeakCard: (Card, Boolean) -> Unit,
    onAddBonusNewCards: () -> Unit,
    onShowAllCards: () -> Unit,
    onClearFilters: () -> Unit
) {
    val card = state.currentCard
    if (card == null) {
        StudyEmptyState(
            state = state,
            onAddBonusNewCards = onAddBonusNewCards,
            onShowAllCards = onShowAllCards,
            onClearFilters = onClearFilters
        )
        return
    }

    val srsRec = state.srsMap[card.idKey]
    val status = SrsEngine.getCardSrsStatus(srsRec)
    val intervals = SrsEngine.previewRatingIntervals(srsRec)
    val canRate = state.isFlipped || state.revealedCardId == card.idKey

    val rotation by animateFloatAsState(
        targetValue = if (state.isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "flashcard-flip"
    )
    val density = LocalDensity.current.density

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Fiszka ${state.currentIndex + 1} z ${state.visibleCards.size}",
            color = FlipkaColors.Muted,
            fontSize = 12.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = FlipkaColors.BgCard,
            border = BorderStroke(
                width = 1.dp,
                color = if (rotation > 90f) FlipkaColors.AccentBorder else FlipkaColors.BorderStrong
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 310.dp)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 14f * density
                }
                .clickable(onClick = onFlipCard)
        ) {
            if (rotation <= 90f) {
                CardFrontFace(
                    card = card,
                    deck = deck,
                    statusLabel = status.label,
                    statusTone = when (status.kind) {
                        SrsBadgeKind.NEW -> PillTone.SLATE
                        SrsBadgeKind.DUE -> PillTone.ACCENT
                        SrsBadgeKind.MASTERED -> PillTone.EMERALD
                    },
                    onSpeak = { onSpeakCard(card, false) },
                    onSpeakSlow = { onSpeakCard(card, true) }
                )
            } else {
                Box(modifier = Modifier.graphicsLayer { rotationY = 180f }) {
                    CardBackFace(
                        card = card,
                        deck = deck,
                        onSpeak = { onSpeakCard(card, false) },
                        onSpeakSlow = { onSpeakCard(card, true) }
                    )
                }
            }
        }

        // Navigation Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPrevCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, FlipkaColors.BorderStrong),
                modifier = Modifier.weight(0.28f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Poprzednia",
                    tint = FlipkaColors.TextPrimary
                )
            }
            OutlinedButton(
                onClick = onFlipCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, FlipkaColors.BorderStrong),
                modifier = Modifier.weight(0.44f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flip,
                    contentDescription = null,
                    tint = FlipkaColors.AccentBright,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Odwróć", color = FlipkaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onNextCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, FlipkaColors.BorderStrong),
                modifier = Modifier.weight(0.28f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Następna",
                    tint = FlipkaColors.TextPrimary
                )
            }
        }

        // SRS Rating Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SrsRatingButton(
                title = "Powtórz",
                interval = intervals.again,
                enabled = canRate,
                bgColor = FlipkaColors.RoseBg,
                borderColor = FlipkaColors.RoseBorder,
                textColor = FlipkaColors.RoseSoft,
                onClick = { onRateCard(Rating.AGAIN) },
                modifier = Modifier.weight(1f)
            )
            SrsRatingButton(
                title = "Trudne",
                interval = intervals.hard,
                enabled = canRate,
                bgColor = FlipkaColors.AccentBg,
                borderColor = FlipkaColors.AccentBorder,
                textColor = FlipkaColors.AccentSoft,
                onClick = { onRateCard(Rating.HARD) },
                modifier = Modifier.weight(1f)
            )
            SrsRatingButton(
                title = "Znam",
                interval = intervals.good,
                enabled = canRate,
                bgColor = FlipkaColors.EmeraldBg,
                borderColor = FlipkaColors.EmeraldBorder,
                textColor = FlipkaColors.EmeraldSoft,
                onClick = { onRateCard(Rating.GOOD) },
                modifier = Modifier.weight(1f)
            )
        }

        if (!canRate) {
            Text(
                text = "Kliknij fiszkę, aby zobaczyć odpowiedź i ją ocenić",
                color = FlipkaColors.MutedDim,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardFrontFace(
    card: Card,
    deck: Deck,
    statusLabel: String,
    statusTone: PillTone,
    onSpeak: () -> Unit,
    onSpeakSlow: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (card.freq != null) {
                FlipkaPill(text = "#${card.freq}", tone = PillTone.SLATE)
            }
            card.groupKey?.let { grp ->
                FlipkaPill(text = SrsEngine.formatGroupValue(deck, grp), tone = PillTone.SLATE)
            }
            card.category?.let { catKey ->
                deck.categories[catKey]?.let { catLabel ->
                    FlipkaPill(text = catLabel, tone = PillTone.SKY)
                }
            }
            FlipkaPill(text = statusLabel, tone = statusTone)
        }

        Spacer(modifier = Modifier.height(32.dp))

        if (!deck.promptText.isNullOrBlank()) {
            Text(
                text = deck.promptText,
                color = FlipkaColors.Muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        Text(
            text = card.front,
            color = FlipkaColors.TextPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 36.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(26.dp))

        if (deck.tts) {
            TtsActionRow(onSpeak = onSpeak, onSpeakSlow = onSpeakSlow)
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Dotknij kartę, aby odwrócić",
            color = FlipkaColors.MutedDim,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun CardBackFace(
    card: Card,
    deck: Deck,
    onSpeak: () -> Unit,
    onSpeakSlow: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = card.front,
                color = FlipkaColors.Muted,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            card.groupKey?.let { grp ->
                Spacer(modifier = Modifier.width(8.dp))
                FlipkaPill(text = SrsEngine.formatGroupValue(deck, grp), tone = PillTone.SLATE)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = deck.backLabel ?: "Odpowiedź",
            color = FlipkaColors.Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = card.back,
            color = FlipkaColors.AccentSoft,
            fontSize = 27.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 33.sp,
            textAlign = TextAlign.Center
        )

        if (!deck.backHint.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = deck.backHint,
                color = FlipkaColors.MutedDim,
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center
            )
        }

        if (!card.desc.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = card.desc,
                color = FlipkaColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
        }

        if (!card.tip.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FlipkaColors.BgInput,
                border = BorderStroke(1.dp, FlipkaColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = deck.tipLabel ?: "Wskazówka",
                        color = FlipkaColors.AccentBright,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = card.tip,
                        color = FlipkaColors.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        if (deck.tts) {
            Spacer(modifier = Modifier.height(18.dp))
            TtsActionRow(onSpeak = onSpeak, onSpeakSlow = onSpeakSlow)
        }
    }
}

@Composable
private fun TtsActionRow(
    onSpeak: () -> Unit,
    onSpeakSlow: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onSpeak,
            colors = ButtonDefaults.buttonColors(
                containerColor = FlipkaColors.AccentBg,
                contentColor = FlipkaColors.AccentSoft
            ),
            border = BorderStroke(1.dp, FlipkaColors.AccentBorder),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Posłuchaj", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
        }

        OutlinedButton(
            onClick = onSpeakSlow,
            border = BorderStroke(1.dp, FlipkaColors.BorderStrong),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SlowMotionVideo,
                contentDescription = null,
                tint = FlipkaColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Wolniej", color = FlipkaColors.TextSecondary, fontSize = 13.5.sp)
        }
    }
}

@Composable
private fun SrsRatingButton(
    title: String,
    interval: String,
    enabled: Boolean,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (enabled) bgColor else FlipkaColors.BgElevated,
        border = BorderStroke(1.dp, if (enabled) borderColor else FlipkaColors.Border),
        modifier = modifier.clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = if (enabled) textColor else FlipkaColors.MutedDim,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = interval,
                color = if (enabled) textColor.copy(alpha = 0.85f) else FlipkaColors.MutedDim,
                fontSize = 11.5.sp
            )
        }
    }
}

@Composable
private fun StudyEmptyState(
    state: FlipkaUiState,
    onAddBonusNewCards: () -> Unit,
    onShowAllCards: () -> Unit,
    onClearFilters: () -> Unit
) {
    val summary = state.studySummary
    val now = System.currentTimeMillis()
    val hasBase = state.baseFilteredCards.isNotEmpty()

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = FlipkaColors.BgCard,
        border = BorderStroke(1.dp, FlipkaColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                state.onlyDue && hasBase && summary?.limitReached == true -> {
                    Text("🎯", fontSize = 44.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Dzienny limit osiągnięty!",
                        style = MaterialTheme.typography.titleLarge,
                        color = FlipkaColors.TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Poznałeś dziś już ${summary.usedNewToday} z ${summary.effectiveLimit} nowych fiszek i powtórzyłeś wszystkie zaplanowane. Wróć jutro lub dobierz kilka dodatkowych.",
                        color = FlipkaColors.Muted,
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = onAddBonusNewCards,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FlipkaColors.Accent,
                            contentColor = Color(0xFF1A1400)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("+5 nowych na dziś", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onShowAllCards) {
                        Text("Przeglądaj wszystkie fiszki", color = FlipkaColors.TextSecondary)
                    }
                }

                state.onlyDue && hasBase -> {
                    val minDue = state.baseFilteredCards
                        .mapNotNull { state.srsMap[it.idKey]?.dueAt }
                        .filter { it > now }
                        .minOrNull()
                    val nextText = if (minDue != null) {
                        val days = SrsEngine.daysUntilDue(minDue, now)
                        val whenStr = if (days <= 1) "jutro" else "za $days dni"
                        "Świetna robota! Najbliższa zaplanowana powtórka: $whenStr."
                    } else {
                        "Wszystkie fiszki w tym widoku są już zaplanowane na kolejne dni."
                    }

                    Text("🎉", fontSize = 44.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Wszystko powtórzone na dziś!",
                        style = MaterialTheme.typography.titleLarge,
                        color = FlipkaColors.EmeraldSoft,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = nextText,
                        color = FlipkaColors.Muted,
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = onShowAllCards,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, FlipkaColors.BorderStrong)
                    ) {
                        Text("Przeglądaj wszystkie fiszki", color = FlipkaColors.TextPrimary)
                    }
                }

                else -> {
                    Text("🔍", fontSize = 42.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Brak fiszek dla wybranych filtrów",
                        style = MaterialTheme.typography.titleLarge,
                        color = FlipkaColors.TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Zmień wyszukiwanie lub wyczyść aktywne filtry.",
                        color = FlipkaColors.Muted,
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = onClearFilters,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, FlipkaColors.BorderStrong)
                    ) {
                        Text("Wyczyść filtry", color = FlipkaColors.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun CardListView(
    state: FlipkaUiState,
    deck: Deck,
    onOpenCard: (Int) -> Unit,
    onSpeakCard: (Card, Boolean) -> Unit,
    onToggleKnown: (Card) -> Unit
) {
    if (state.visibleCards.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Brak fiszek do wyświetlenia.", color = FlipkaColors.Muted)
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(state.visibleCards, key = { _, c -> c.idKey }) { idx, card ->
            val srsRec = state.srsMap[card.idKey]
            val status = SrsEngine.getCardSrsStatus(srsRec)
            val tone = when (status.kind) {
                SrsBadgeKind.NEW -> PillTone.SLATE
                SrsBadgeKind.DUE -> PillTone.ACCENT
                SrsBadgeKind.MASTERED -> PillTone.EMERALD
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FlipkaColors.BgCard,
                border = BorderStroke(1.dp, FlipkaColors.Border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCard(idx) }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = card.front,
                                color = FlipkaColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = card.back,
                                color = FlipkaColors.AccentSoft,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (deck.tts) {
                                IconButton(
                                    onClick = { onSpeakCard(card, false) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = "Posłuchaj",
                                        tint = FlipkaColors.AccentSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onSpeakCard(card, true) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SlowMotionVideo,
                                        contentDescription = "Wolniej",
                                        tint = FlipkaColors.Muted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            FlipkaPill(
                                text = status.label,
                                tone = tone,
                                modifier = Modifier.clickable { onToggleKnown(card) }
                            )
                        }
                    }

                    if (!card.desc.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = card.desc,
                            color = FlipkaColors.Muted,
                            fontSize = 12.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
