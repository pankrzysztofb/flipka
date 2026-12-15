package pl.pankrzysztofb.flipka.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.pankrzysztofb.flipka.FlipkaApp
import pl.pankrzysztofb.flipka.data.model.AppPreferences
import pl.pankrzysztofb.flipka.data.model.Card
import pl.pankrzysztofb.flipka.data.model.CatalogDeckMeta
import pl.pankrzysztofb.flipka.data.model.DailyRecord
import pl.pankrzysztofb.flipka.data.model.Deck
import pl.pankrzysztofb.flipka.data.model.InstalledDeckRecord
import pl.pankrzysztofb.flipka.data.model.SrsRecord
import pl.pankrzysztofb.flipka.domain.DeckDueSummary
import pl.pankrzysztofb.flipka.domain.DeckGroupMeta
import pl.pankrzysztofb.flipka.domain.Rating
import pl.pankrzysztofb.flipka.domain.SrsEngine
import pl.pankrzysztofb.flipka.notifications.FlipkaNotificationManager
import pl.pankrzysztofb.flipka.notifications.ReminderScheduler
import pl.pankrzysztofb.flipka.tts.FlipkaTtsManager
import pl.pankrzysztofb.flipka.tts.TtsVoiceInfo
import java.text.Collator
import java.util.Locale

enum class FlipkaScreen {
    HOME,
    CATALOG,
    STUDY,
    SETTINGS
}

enum class StudyTab {
    FLASHCARDS,
    LIST
}

enum class SortOption(val label: String) {
    DEFAULT("Domyślna kolejność"),
    GROUP("Wg grupy / tomu"),
    ALPHA("Alfabetycznie A–Z"),
    RANDOM("Losowa kolejność")
}

enum class GroupFilterMode {
    UPTO,
    EXACT
}

data class HomeDeckUiItem(
    val record: InstalledDeckRecord,
    val totalCards: Int,
    val summary: DeckDueSummary,
    val isBusy: Boolean
)

data class FlipkaUiState(
    val screen: FlipkaScreen = FlipkaScreen.HOME,
    val previousScreenBeforeSettings: FlipkaScreen = FlipkaScreen.HOME,
    val preferences: AppPreferences = AppPreferences(),
    val hasNotificationPermission: Boolean = true,

    // Home
    val homeDecks: List<HomeDeckUiItem> = emptyList(),
    val totalDueAll: Int = 0,
    val totalCardsAll: Int = 0,
    val busyDeckIds: Set<String> = emptySet(),
    val isInitialLoading: Boolean = true,

    // Catalog
    val catalogDecks: List<CatalogDeckMeta> = emptyList(),
    val catalogLoading: Boolean = false,
    val catalogError: String? = null,
    val catalogSearch: String = "",

    // Study
    val activeDeck: Deck? = null,
    val srsMap: Map<String, SrsRecord> = emptyMap(),
    val dailyRecord: DailyRecord? = null,
    val studyTab: StudyTab = StudyTab.FLASHCARDS,
    val filtersOpen: Boolean = false,
    val voiceOpen: Boolean = false,
    val selectedGroup: String? = null,
    val groupMode: GroupFilterMode = GroupFilterMode.UPTO,
    val selectedCategory: String = "all",
    val studySearch: String = "",
    val sortOption: SortOption = SortOption.DEFAULT,
    val onlyDue: Boolean = true,
    val currentIndex: Int = 0,
    val isFlipped: Boolean = false,
    val revealedCardId: String? = null,
    val sessionDeferred: Map<String, Int> = emptyMap(),
    val sessionDeferCounter: Int = 0,
    val randomOrder: List<String> = emptyList(),
    val baseFilteredCards: List<Card> = emptyList(),
    val visibleCards: List<Card> = emptyList(),
    val studySummary: DeckDueSummary? = null,
    val groupMeta: DeckGroupMeta = DeckGroupMeta(emptyList(), false, false),

    // TTS
    val availableVoices: List<TtsVoiceInfo> = emptyList(),
    val isSpeaking: Boolean = false,
    val ttsWarning: String? = null,

    // Dialogs
    val uninstallTargetDeckId: String? = null,
    val showResetProgressDialog: Boolean = false
) {
    val activeFiltersCount: Int
        get() {
            var count = 0
            if (studySearch.isNotBlank()) count++
            if (selectedCategory != "all") count++
            if (selectedGroup != null) count++
            if (sortOption != SortOption.DEFAULT) count++
            return count
        }

    val currentCard: Card?
        get() = visibleCards.getOrNull(currentIndex)
}

class FlipkaViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = (application as FlipkaApp).repository
    private val ttsManager = FlipkaTtsManager(appContext)
    private val polishCollator = Collator.getInstance(Locale("pl", "PL")).apply {
        strength = Collator.PRIMARY
    }

    private val _uiState = MutableStateFlow(FlipkaUiState())
    val uiState: StateFlow<FlipkaUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var lastActiveDateKey = SrsEngine.localDateKey()

    init {
        viewModelScope.launch {
            ttsManager.availableVoices.collect { voices ->
                _uiState.update { it.copy(availableVoices = voices) }
            }
        }
        viewModelScope.launch {
            ttsManager.isSpeaking.collect { speaking ->
                _uiState.update { it.copy(isSpeaking = speaking) }
            }
        }
        viewModelScope.launch {
            ttsManager.warningMessage.collect { warning ->
                _uiState.update { it.copy(ttsWarning = warning) }
            }
        }

        viewModelScope.launch {
            loadInitialData()
        }
    }

    override fun onCleared() {
        ttsManager.shutdown()
        super.onCleared()
    }

    private fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private suspend fun loadInitialData() {
        val prefs = repository.getPreferences()
        val hasPerm = FlipkaNotificationManager.hasNotificationPermission(appContext)
        _uiState.update {
            it.copy(
                preferences = prefs,
                hasNotificationPermission = hasPerm,
                isInitialLoading = false
            )
        }
        reloadHomeDecks(syncNotification = true)
        ReminderScheduler.rescheduleAll(appContext, prefs)

        // Silent background update of installed decks from GitHub Pages
        viewModelScope.launch {
            val updated = repository.autoUpdateInstalledDecks(force = false)
            if (updated.isNotEmpty()) {
                reloadHomeDecks(syncNotification = true)
                val activeId = _uiState.value.activeDeck?.id
                val updatedActive = updated.firstOrNull { it.id == activeId }
                if (updatedActive != null) {
                    refreshActiveDeckState(updatedActive)
                }
                val text = if (updated.size == 1) {
                    "Zaktualizowano w tle: ${updated.first().title}"
                } else {
                    "Zaktualizowano w tle: ${SrsEngine.pluralPl(updated.size, "talię", "talie", "talii")}"
                }
                emitMessage(text)
            }
        }
    }

    fun onAppResumed() {
        val hasPerm = FlipkaNotificationManager.hasNotificationPermission(appContext)
        val nowDateKey = SrsEngine.localDateKey()
        val dayChanged = nowDateKey != lastActiveDateKey
        lastActiveDateKey = nowDateKey

        _uiState.update { it.copy(hasNotificationPermission = hasPerm) }

        viewModelScope.launch {
            reloadHomeDecks(syncNotification = true)
            if (dayChanged) {
                val active = _uiState.value.activeDeck
                if (active != null) {
                    refreshActiveDeckState(active)
                }
            }
            val updated = repository.autoUpdateInstalledDecks(force = false)
            if (updated.isNotEmpty()) {
                reloadHomeDecks(syncNotification = true)
                val activeId = _uiState.value.activeDeck?.id
                updated.firstOrNull { it.id == activeId }?.let { refreshActiveDeckState(it) }
            }
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasNotificationPermission = granted) }
        viewModelScope.launch {
            val prefs = _uiState.value.preferences
            if (granted) {
                ReminderScheduler.rescheduleAll(appContext, prefs)
                FlipkaNotificationManager.syncDueNotification(
                    context = appContext,
                    repository = repository,
                    alertUser = false
                )
                emitMessage("Powiadomienia włączone!")
            } else {
                emitMessage("Brak zgody na powiadomienia — możesz włączyć ją w ustawieniach systemu.")
            }
        }
    }

    private suspend fun reloadHomeDecks(syncNotification: Boolean) {
        val prefs = repository.getPreferences()
        val decks = repository.getInstalledDecks()
        val now = System.currentTimeMillis()
        val busy = _uiState.value.busyDeckIds

        var totalDue = 0
        var totalCards = 0
        val items = decks.map { rec ->
            val srsMap = repository.getSrsMap(rec.id)
            val daily = repository.getDailyRecord(rec.id, now)
            val summary = SrsEngine.getDeckDueSummary(
                cards = rec.deck.cards,
                srsMap = srsMap,
                dailyNewLimit = prefs.dailyNewLimit,
                dailyRecord = daily,
                nowMillis = now
            )
            totalDue += summary.dueCount
            totalCards += rec.deck.cards.size
            HomeDeckUiItem(
                record = rec,
                totalCards = rec.deck.cards.size,
                summary = summary,
                isBusy = rec.id in busy
            )
        }

        _uiState.update {
            it.copy(
                preferences = prefs,
                homeDecks = items,
                totalDueAll = totalDue,
                totalCardsAll = totalCards
            )
        }

        if (syncNotification) {
            FlipkaNotificationManager.syncDueNotification(
                context = appContext,
                repository = repository,
                alertUser = false
            )
        }
    }

    // ==================== Navigation ====================

    fun navigateHome() {
        ttsManager.stop()
        _uiState.update { it.copy(screen = FlipkaScreen.HOME) }
        viewModelScope.launch { reloadHomeDecks(syncNotification = true) }
    }

    fun openCatalog() {
        ttsManager.stop()
        _uiState.update {
            it.copy(
                screen = FlipkaScreen.CATALOG,
                catalogSearch = ""
            )
        }
        fetchCatalog()
    }

    fun openSettings() {
        ttsManager.stop()
        val current = _uiState.value.screen
        val returnTo = if (current == FlipkaScreen.SETTINGS) {
            _uiState.value.previousScreenBeforeSettings
        } else {
            current
        }
        _uiState.update {
            it.copy(
                screen = FlipkaScreen.SETTINGS,
                previousScreenBeforeSettings = returnTo,
                hasNotificationPermission = FlipkaNotificationManager.hasNotificationPermission(appContext)
            )
        }
    }

    fun closeSettings() {
        val target = _uiState.value.previousScreenBeforeSettings
        _uiState.update { it.copy(screen = target) }
        if (target == FlipkaScreen.HOME) {
            viewModelScope.launch { reloadHomeDecks(syncNotification = true) }
        } else if (target == FlipkaScreen.STUDY) {
            _uiState.value.activeDeck?.let { recomputeStudyCards() }
        }
    }

    fun handleBackPress(): Boolean {
        val state = _uiState.value
        return when (state.screen) {
            FlipkaScreen.SETTINGS -> {
                closeSettings()
                true
            }
            FlipkaScreen.CATALOG -> {
                navigateHome()
                true
            }
            FlipkaScreen.STUDY -> {
                if (state.filtersOpen || state.voiceOpen) {
                    _uiState.update { it.copy(filtersOpen = false, voiceOpen = false) }
                } else {
                    navigateHome()
                }
                true
            }
            FlipkaScreen.HOME -> false
        }
    }

    // ==================== Catalog ====================

    fun setCatalogSearch(query: String) {
        _uiState.update { it.copy(catalogSearch = query) }
    }

    fun fetchCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(catalogLoading = true, catalogError = null) }
            runCatching {
                repository.fetchCatalog()
            }.onSuccess { decks ->
                _uiState.update {
                    it.copy(
                        catalogDecks = decks,
                        catalogLoading = false,
                        catalogError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        catalogLoading = false,
                        catalogError = "Nie udało się pobrać katalogu (${err.message ?: "błąd sieci"}). Sprawdź internet i adres GitHub Pages w ustawieniach."
                    )
                }
            }
        }
    }

    fun installOrUpdateDeck(meta: CatalogDeckMeta, isUpdate: Boolean) {
        if (meta.id in _uiState.value.busyDeckIds) return
        viewModelScope.launch {
            setDeckBusy(meta.id, true)
            runCatching {
                repository.downloadAndInstallDeck(meta)
            }.onSuccess { rec ->
                reloadHomeDecks(syncNotification = true)
                if (_uiState.value.activeDeck?.id == rec.id) {
                    refreshActiveDeckState(rec.deck)
                }
                emitMessage(if (isUpdate) "Zaktualizowano: ${rec.deck.title}" else "Zainstalowano: ${rec.deck.title}")
            }.onFailure { err ->
                emitMessage("Nie udało się pobrać talii (${err.message ?: "błąd sieci"}).")
            }
            setDeckBusy(meta.id, false)
        }
    }

    fun updateInstalledDeck(deckId: String) {
        val item = _uiState.value.homeDecks.firstOrNull { it.record.id == deckId } ?: return
        val meta = CatalogDeckMeta(
            id = item.record.id,
            title = item.record.deck.title,
            file = item.record.file
        )
        installOrUpdateDeck(meta, isUpdate = true)
    }

    private fun setDeckBusy(deckId: String, busy: Boolean) {
        _uiState.update { state ->
            val nextBusy = if (busy) state.busyDeckIds + deckId else state.busyDeckIds - deckId
            state.copy(
                busyDeckIds = nextBusy,
                homeDecks = state.homeDecks.map { it.copy(isBusy = it.record.id in nextBusy) }
            )
        }
    }

    fun promptUninstallDeck(deckId: String) {
        _uiState.update { it.copy(uninstallTargetDeckId = deckId) }
    }

    fun dismissUninstallDialog() {
        _uiState.update { it.copy(uninstallTargetDeckId = null) }
    }

    fun confirmUninstallDeck(clearProgress: Boolean) {
        val deckId = _uiState.value.uninstallTargetDeckId ?: return
        val title = _uiState.value.homeDecks.firstOrNull { it.record.id == deckId }?.record?.deck?.title ?: deckId
        _uiState.update { it.copy(uninstallTargetDeckId = null) }

        viewModelScope.launch {
            repository.uninstallDeck(deckId, clearProgress)
            if (_uiState.value.activeDeck?.id == deckId) {
                _uiState.update { it.copy(activeDeck = null) }
                if (_uiState.value.screen == FlipkaScreen.STUDY) {
                    _uiState.update { it.copy(screen = FlipkaScreen.HOME) }
                }
            }
            reloadHomeDecks(syncNotification = true)
            emitMessage("Usunięto talię: $title")
        }
    }

    // ==================== Study ====================

    fun openDeck(deckId: String) {
        ttsManager.stop()
        viewModelScope.launch {
            val rec = repository.getInstalledDeck(deckId)
            if (rec == null) {
                navigateHome()
                return@launch
            }
            val srsMap = repository.getSrsMap(rec.id)
            val daily = repository.getDailyRecord(rec.id)
            val randomIds = rec.deck.cards.map { it.idKey }.shuffled()
            val groupMeta = SrsEngine.getDeckGroupMeta(rec.deck)

            repository.updatePreferences { it.copy(lastDeckId = rec.id) }
            ttsManager.refreshVoicesForLanguage(rec.deck.lang ?: "pl-PL")

            _uiState.update {
                it.copy(
                    screen = FlipkaScreen.STUDY,
                    activeDeck = rec.deck,
                    srsMap = srsMap,
                    dailyRecord = daily,
                    studyTab = StudyTab.FLASHCARDS,
                    filtersOpen = false,
                    voiceOpen = false,
                    selectedGroup = null,
                    groupMode = GroupFilterMode.UPTO,
                    selectedCategory = "all",
                    studySearch = "",
                    sortOption = SortOption.DEFAULT,
                    onlyDue = true,
                    currentIndex = 0,
                    isFlipped = false,
                    revealedCardId = null,
                    sessionDeferred = emptyMap(),
                    sessionDeferCounter = 0,
                    randomOrder = randomIds,
                    groupMeta = groupMeta
                )
            }
            recomputeStudyCards(autoSpeak = false)
        }
    }

    private suspend fun refreshActiveDeckState(updatedDeck: Deck) {
        val srsMap = repository.getSrsMap(updatedDeck.id)
        val daily = repository.getDailyRecord(updatedDeck.id)
        val groupMeta = SrsEngine.getDeckGroupMeta(updatedDeck)
        val prevCardId = _uiState.value.currentCard?.idKey
        _uiState.update {
            it.copy(
                activeDeck = updatedDeck,
                srsMap = srsMap,
                dailyRecord = daily,
                groupMeta = groupMeta
            )
        }
        recomputeStudyCards(preserveCardId = prevCardId)
    }

    private fun recomputeStudyCards(
        autoSpeak: Boolean = false,
        preserveCardId: String? = null
    ) {
        val state = _uiState.value
        val deck = state.activeDeck ?: return
        val groupMeta = state.groupMeta
        val q = state.studySearch.trim().lowercase(Locale.ROOT)

        val base = deck.cards.filter { card ->
            if (state.selectedGroup != null) {
                val cg = card.groupKey ?: return@filter false
                if (groupMeta.supportsCumulative && state.groupMode == GroupFilterMode.UPTO) {
                    val cardNum = card.groupIntOrNull ?: return@filter false
                    val targetNum = state.selectedGroup.toIntOrNull() ?: return@filter false
                    if (cardNum > targetNum) return@filter false
                } else {
                    if (cg != state.selectedGroup) return@filter false
                }
            }
            if (state.selectedCategory != "all" && card.category != state.selectedCategory) {
                return@filter false
            }
            if (q.isNotEmpty()) {
                val hay = "${card.front} ${card.back} ${card.desc.orEmpty()} ${card.tip.orEmpty()}".lowercase(Locale.ROOT)
                if (q !in hay) return@filter false
            }
            true
        }

        val sortedBase = when (state.sortOption) {
            SortOption.DEFAULT -> base.sortedBy { it.freq ?: it.idNumericOrNull ?: Int.MAX_VALUE }
            SortOption.GROUP -> if (groupMeta.isNumeric) {
                base.sortedWith(
                    compareBy<Card> { it.groupIntOrNull ?: Int.MAX_VALUE }
                        .thenBy { it.freq ?: it.idNumericOrNull ?: Int.MAX_VALUE }
                )
            } else {
                base.sortedWith { a, b ->
                    val cmp = polishCollator.compare(a.groupKey.orEmpty(), b.groupKey.orEmpty())
                    if (cmp != 0) cmp else (a.freq ?: a.idNumericOrNull ?: Int.MAX_VALUE)
                        .compareTo(b.freq ?: b.idNumericOrNull ?: Int.MAX_VALUE)
                }
            }
            SortOption.ALPHA -> base.sortedWith { a, b -> polishCollator.compare(a.front, b.front) }
            SortOption.RANDOM -> {
                val orderMap = state.randomOrder.withIndex().associate { (i, id) -> id to i }
                base.sortedBy { orderMap[it.idKey] ?: Int.MAX_VALUE }
            }
        }

        val now = System.currentTimeMillis()
        val summary = SrsEngine.getDeckDueSummary(
            cards = sortedBase,
            srsMap = state.srsMap,
            dailyNewLimit = state.preferences.dailyNewLimit,
            dailyRecord = state.dailyRecord,
            nowMillis = now
        )

        val visible = if (!state.onlyDue) {
            sortedBase
        } else {
            summary.dueCards.sortedBy { state.sessionDeferred[it.idKey] ?: 0 }
        }

        val nextIdx = when {
            visible.isEmpty() -> 0
            preserveCardId != null -> {
                val idx = visible.indexOfFirst { it.idKey == preserveCardId }
                if (idx >= 0) idx else state.currentIndex.coerceIn(0, visible.lastIndex)
            }
            else -> state.currentIndex.coerceIn(0, visible.lastIndex)
        }

        val nextCard = visible.getOrNull(nextIdx)
        val keepRevealed = if (!state.isFlipped && state.revealedCardId != nextCard?.idKey) null else state.revealedCardId

        _uiState.update {
            it.copy(
                baseFilteredCards = sortedBase,
                visibleCards = visible,
                studySummary = summary,
                currentIndex = nextIdx,
                revealedCardId = keepRevealed
            )
        }

        if (autoSpeak && nextCard != null && deck.tts && state.preferences.autoplay && state.studyTab == StudyTab.FLASHCARDS) {
            speakCard(nextCard, slow = false)
        }
    }

    fun setStudyTab(tab: StudyTab) {
        ttsManager.stop()
        _uiState.update { it.copy(studyTab = tab) }
    }

    fun toggleFiltersDrawer() {
        _uiState.update { it.copy(filtersOpen = !it.filtersOpen, voiceOpen = false) }
    }

    fun toggleVoiceDrawer() {
        val deck = _uiState.value.activeDeck
        if (deck?.tts == false) return
        _uiState.update { it.copy(voiceOpen = !it.voiceOpen, filtersOpen = false) }
        ttsManager.refreshVoicesForLanguage(deck?.lang ?: "pl-PL")
    }

    fun setStudySearch(query: String) {
        _uiState.update { it.copy(studySearch = query, currentIndex = 0, isFlipped = false, revealedCardId = null) }
        recomputeStudyCards()
    }

    fun setSortOption(option: SortOption) {
        val newRandom = if (option == SortOption.RANDOM) {
            _uiState.value.activeDeck?.cards?.map { it.idKey }?.shuffled().orEmpty()
        } else {
            _uiState.value.randomOrder
        }
        _uiState.update {
            it.copy(
                sortOption = option,
                randomOrder = newRandom,
                currentIndex = 0,
                isFlipped = false,
                revealedCardId = null
            )
        }
        recomputeStudyCards()
    }

    fun setCategory(categoryKey: String) {
        _uiState.update { it.copy(selectedCategory = categoryKey, currentIndex = 0, isFlipped = false, revealedCardId = null) }
        recomputeStudyCards()
    }

    fun setSelectedGroup(groupKey: String?) {
        _uiState.update { it.copy(selectedGroup = groupKey, currentIndex = 0, isFlipped = false, revealedCardId = null) }
        recomputeStudyCards()
    }

    fun setGroupFilterMode(mode: GroupFilterMode) {
        _uiState.update { it.copy(groupMode = mode, currentIndex = 0, isFlipped = false, revealedCardId = null) }
        recomputeStudyCards()
    }

    fun setOnlyDue(onlyDue: Boolean) {
        _uiState.update { it.copy(onlyDue = onlyDue, currentIndex = 0, isFlipped = false, revealedCardId = null) }
        recomputeStudyCards()
    }

    fun clearStudyFilters() {
        _uiState.update {
            it.copy(
                selectedGroup = null,
                selectedCategory = "all",
                studySearch = "",
                sortOption = SortOption.DEFAULT,
                onlyDue = false,
                currentIndex = 0,
                isFlipped = false,
                revealedCardId = null
            )
        }
        recomputeStudyCards()
        emitMessage("Wyczyszczono filtry")
    }

    fun flipCard() {
        val card = _uiState.value.currentCard ?: return
        _uiState.update { state ->
            val nextFlipped = !state.isFlipped
            state.copy(
                isFlipped = nextFlipped,
                revealedCardId = if (nextFlipped) card.idKey else state.revealedCardId
            )
        }
    }

    fun goPrev() {
        val visible = _uiState.value.visibleCards
        if (visible.isEmpty()) return
        ttsManager.stop()
        val prevIdx = if (_uiState.value.currentIndex <= 0) visible.lastIndex else _uiState.value.currentIndex - 1
        _uiState.update { it.copy(currentIndex = prevIdx, isFlipped = false, revealedCardId = null) }
        recomputeStudyCards(autoSpeak = true)
    }

    fun goNext() {
        val visible = _uiState.value.visibleCards
        if (visible.isEmpty()) return
        ttsManager.stop()
        val nextIdx = if (_uiState.value.currentIndex >= visible.lastIndex) 0 else _uiState.value.currentIndex + 1
        _uiState.update { it.copy(currentIndex = nextIdx, isFlipped = false, revealedCardId = null) }
        recomputeStudyCards(autoSpeak = true)
    }

    fun openCardFromList(index: Int) {
        val visible = _uiState.value.visibleCards
        if (index !in visible.indices) return
        ttsManager.stop()
        _uiState.update {
            it.copy(
                studyTab = StudyTab.FLASHCARDS,
                currentIndex = index,
                isFlipped = false,
                revealedCardId = null
            )
        }
    }

    fun rateCurrentCard(rating: Rating) {
        val state = _uiState.value
        val deck = state.activeDeck ?: return
        val card = state.currentCard ?: return
        if (!state.isFlipped && state.revealedCardId != card.idKey) return

        ttsManager.stop()

        viewModelScope.launch {
            val (nextSrsMap, nextDaily) = repository.rateCard(deck.id, card.idKey, rating)
            val nextRec = nextSrsMap[card.idKey]
            val days = SrsEngine.INTERVALS_DAYS[nextRec?.level ?: 0]

            if (rating == Rating.AGAIN) {
                val nextCounter = state.sessionDeferCounter + 1
                val nextDeferred = state.sessionDeferred + (card.idKey to nextCounter)
                _uiState.update {
                    it.copy(
                        srsMap = nextSrsMap,
                        dailyRecord = nextDaily,
                        sessionDeferred = nextDeferred,
                        sessionDeferCounter = nextCounter,
                        isFlipped = false,
                        revealedCardId = null
                    )
                }
                emitMessage("↻ Powtórz: ${card.front} (wróci w tej sesji)")
                if (state.onlyDue) {
                    recomputeStudyCards(autoSpeak = true)
                } else {
                    recomputeStudyCards(autoSpeak = false)
                    goNext()
                }
            } else {
                val nextDeferred = state.sessionDeferred - card.idKey
                val prefix = if (rating == Rating.HARD) "⚡ Trudne" else "✓ Znam"
                val intervalLabel = SrsEngine.formatIntervalDays(days)
                _uiState.update {
                    it.copy(
                        srsMap = nextSrsMap,
                        dailyRecord = nextDaily,
                        sessionDeferred = nextDeferred,
                        isFlipped = false,
                        revealedCardId = null
                    )
                }
                emitMessage("$prefix: ${card.front} — powtórka za $intervalLabel")
                if (state.onlyDue) {
                    recomputeStudyCards(autoSpeak = true)
                } else {
                    recomputeStudyCards(autoSpeak = false)
                    goNext()
                }
            }

            // Quietly update persistent notification count (and auto-clear when 0!)
            val remainingDue = FlipkaNotificationManager.syncDueNotification(
                context = appContext,
                repository = repository,
                alertUser = false
            )
            if (remainingDue == 0) {
                reloadHomeDecks(syncNotification = false)
            }
        }
    }

    fun toggleCardKnownFromList(card: Card) {
        val deck = _uiState.value.activeDeck ?: return
        viewModelScope.launch {
            val (nextSrsMap, nextDaily) = repository.toggleCardKnown(deck.id, card.idKey)
            _uiState.update { it.copy(srsMap = nextSrsMap, dailyRecord = nextDaily) }
            recomputeStudyCards()
            FlipkaNotificationManager.syncDueNotification(
                context = appContext,
                repository = repository,
                alertUser = false
            )
        }
    }

    fun addBonusNewCards(delta: Int = 5) {
        val deck = _uiState.value.activeDeck ?: return
        viewModelScope.launch {
            val updatedDaily = repository.addDailyBonusQuota(deck.id, delta)
            _uiState.update {
                it.copy(
                    dailyRecord = updatedDaily,
                    currentIndex = 0,
                    isFlipped = false,
                    revealedCardId = null
                )
            }
            recomputeStudyCards(autoSpeak = true)
            FlipkaNotificationManager.syncDueNotification(
                context = appContext,
                repository = repository,
                alertUser = false
            )
            emitMessage("Dodano +$delta nowych fiszek na dziś")
        }
    }

    fun showResetProgressDialog() {
        _uiState.update { it.copy(showResetProgressDialog = true) }
    }

    fun dismissResetProgressDialog() {
        _uiState.update { it.copy(showResetProgressDialog = false) }
    }

    fun confirmResetDeckProgress() {
        val deck = _uiState.value.activeDeck ?: return
        _uiState.update { it.copy(showResetProgressDialog = false) }
        viewModelScope.launch {
            repository.clearProgressForDeck(deck.id)
            _uiState.update {
                it.copy(
                    srsMap = emptyMap(),
                    dailyRecord = DailyRecord(date = SrsEngine.localDateKey()),
                    sessionDeferred = emptyMap(),
                    sessionDeferCounter = 0,
                    currentIndex = 0,
                    isFlipped = false,
                    revealedCardId = null
                )
            }
            recomputeStudyCards()
            FlipkaNotificationManager.syncDueNotification(
                context = appContext,
                repository = repository,
                alertUser = false
            )
            emitMessage("Zresetowano postęp dla: ${deck.title}")
        }
    }

    // ==================== TTS ====================

    fun speakCard(card: Card, slow: Boolean) {
        val deck = _uiState.value.activeDeck
        val text = SrsEngine.getCardSpeakText(deck, card)
        speakText(text, slow = slow)
    }

    fun speakText(text: String, slow: Boolean) {
        val deck = _uiState.value.activeDeck
        val lang = deck?.lang ?: "pl-PL"
        val langPrefix = lang.lowercase(Locale.ROOT).substringBefore('-')
        val prefs = _uiState.value.preferences
        val voiceId = prefs.voicesByLang[langPrefix]
        val ok = ttsManager.speak(
            text = text,
            langTag = lang,
            rate = prefs.rate,
            slow = slow,
            preferredVoiceId = voiceId
        )
        if (!ok) {
            emitMessage("Syntezator mowy nie jest gotowy lub brak głosu w systemie.")
        }
    }

    fun selectVoice(voiceId: String) {
        val lang = _uiState.value.activeDeck?.lang ?: "pl-PL"
        val langPrefix = lang.lowercase(Locale.ROOT).substringBefore('-')
        viewModelScope.launch {
            val updated = repository.updatePreferences { prefs ->
                prefs.copy(voicesByLang = prefs.voicesByLang + (langPrefix to voiceId))
            }
            _uiState.update { it.copy(preferences = updated) }
            speakText("Flipka", slow = false)
        }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.2f)
        viewModelScope.launch {
            val updated = repository.updatePreferences { it.copy(rate = clamped) }
            _uiState.update { it.copy(preferences = updated) }
        }
    }

    fun setAutoplay(enabled: Boolean) {
        viewModelScope.launch {
            val updated = repository.updatePreferences { it.copy(autoplay = enabled) }
            _uiState.update { it.copy(preferences = updated) }
            emitMessage(if (enabled) "Automatyczne czytanie włączone" else "Automatyczne czytanie wyłączone")
        }
    }

    // ==================== Settings & Notifications ====================

    fun setDailyNewLimit(limit: Int) {
        val safe = limit.coerceIn(0, 999)
        viewModelScope.launch {
            val updated = repository.updatePreferences { it.copy(dailyNewLimit = safe) }
            _uiState.update { it.copy(preferences = updated) }
            recomputeStudyCards()
            reloadHomeDecks(syncNotification = true)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val updated = repository.updatePreferences { it.copy(notificationsEnabled = enabled) }
            _uiState.update { it.copy(preferences = updated) }
            ReminderScheduler.rescheduleAll(appContext, updated)
            if (enabled) {
                FlipkaNotificationManager.syncDueNotification(
                    context = appContext,
                    repository = repository,
                    alertUser = false
                )
            }
        }
    }

    fun setStickyNotification(sticky: Boolean) {
        viewModelScope.launch {
            val updated = repository.updatePreferences { it.copy(stickyNotification = sticky) }
            _uiState.update { it.copy(preferences = updated) }
            FlipkaNotificationManager.syncDueNotification(
                context = appContext,
                repository = repository,
                alertUser = false
            )
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            val updated = repository.updatePreferences {
                it.copy(
                    reminderHour = hour.coerceIn(0, 23),
                    reminderMinute = minute.coerceIn(0, 59)
                )
            }
            _uiState.update { it.copy(preferences = updated) }
            ReminderScheduler.rescheduleAll(appContext, updated)
            val formatted = String.format(Locale.ROOT, "%02d:%02d", updated.reminderHour, updated.reminderMinute)
            emitMessage("Godzina przypomnienia ustawiona na $formatted")
        }
    }

    fun triggerNotificationNow() {
        viewModelScope.launch {
            if (!FlipkaNotificationManager.hasNotificationPermission(appContext)) {
                emitMessage("Najpierw przyznaj uprawnienie do powiadomień.")
                return@launch
            }
            val due = FlipkaNotificationManager.syncDueNotification(
                context = appContext,
                repository = repository,
                alertUser = true,
                showTestIfZero = true
            )
            if (due > 0) {
                emitMessage("Wysłano powiadomienie (${SrsEngine.pluralPl(due, "fiszka", "fiszki", "fiszek")} na dziś)")
            } else {
                emitMessage("Wysłano testowe powiadomienie (wszystko na dziś ukończone)")
            }
        }
    }

    fun setCatalogBaseUrl(url: String) {
        val clean = url.trim().ifBlank { AppPreferences.DEFAULT_CATALOG_BASE_URL }
        viewModelScope.launch {
            val updated = repository.updatePreferences { it.copy(catalogBaseUrl = clean) }
            _uiState.update { it.copy(preferences = updated) }
            emitMessage("Zapisano adres katalogu talii")
        }
    }

    // ==================== Backup Export / Import ====================

    suspend fun buildBackupJson(): String = repository.exportBackupJson()

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                repository.importBackupJson(rawJson)
            }.onSuccess { count ->
                val prefs = repository.getPreferences()
                _uiState.update { it.copy(preferences = prefs) }
                ReminderScheduler.rescheduleAll(appContext, prefs)
                reloadHomeDecks(syncNotification = true)
                _uiState.value.activeDeck?.let { refreshActiveDeckState(it) }
                emitMessage("Przywrócono postęp (${SrsEngine.pluralPl(count, "talia", "talie", "talii")})")
            }.onFailure { err ->
                emitMessage("Nie udało się wczytać kopii: ${err.message ?: "zły format JSON"}")
            }
        }
    }
}
