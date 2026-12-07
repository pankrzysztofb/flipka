(() => {
  'use strict';

  const LAST_DECK_KEY = 'flipka_last_deck_v1';
  const PREFS_KEY = 'flipka_prefs_v1';
  const FALLBACK_DECKS_KEY = 'flipka_installed_decks_v1';
  const DB_NAME = 'flipka_db_v1';
  const DB_STORE = 'installed_decks';

  const MS_PER_DAY = 24 * 60 * 60 * 1000;
  const SRS_INTERVALS_DAYS = [0, 1, 3, 7, 14, 30];

  /* ==================== Utilities ==================== */

  function escapeHtml(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function pluralPl(n, one, few, many) {
    const abs = Math.abs(n);
    const mod10 = abs % 10;
    const mod100 = abs % 100;
    if (abs === 1) return `${n} ${one}`;
    if (mod10 >= 2 && mod10 <= 4 && !(mod100 >= 12 && mod100 <= 14)) return `${n} ${few}`;
    return `${n} ${many}`;
  }

  function formatLangBadge(lang) {
    if (!lang) return '';
    return String(lang).toUpperCase();
  }

  /* ==================== SRS Spaced Repetition Engine ==================== */

  function startOfLocalDay(ts = Date.now()) {
    const d = new Date(ts);
    d.setHours(0, 0, 0, 0);
    return d.getTime();
  }

  function dueTimestampForDays(days) {
    if (days <= 0) return Date.now();
    const d = new Date();
    d.setHours(0, 0, 0, 0);
    d.setDate(d.getDate() + days);
    return d.getTime();
  }

  function daysUntilDue(dueAt, now = Date.now()) {
    const todayStart = startOfLocalDay(now);
    const dueStart = startOfLocalDay(dueAt);
    return Math.round((dueStart - todayStart) / MS_PER_DAY);
  }

  function formatIntervalDays(days) {
    if (days <= 0) return 'Dziś';
    if (days === 1) return '1 dzień';
    return `${days} dni`;
  }

  function isCardDue(srsRec, now = Date.now()) {
    if (!srsRec) return true;
    return (srsRec.dueAt || 0) <= now;
  }

  function getNextLevelForRating(srsRec, rating) {
    const maxLevel = SRS_INTERVALS_DAYS.length - 1;
    const currentLevel = srsRec ? (srsRec.level || 0) : 0;

    if (rating === 'again') return 0;
    if (rating === 'hard') {
      if (currentLevel === 0) return 1;
      if (currentLevel >= maxLevel) return maxLevel - 1;
      return currentLevel;
    }
    // rating === 'good'
    if (currentLevel === 0) return 2;
    return Math.min(maxLevel, currentLevel + 1);
  }

  function previewRatingIntervals(srsRec) {
    return {
      again: formatIntervalDays(SRS_INTERVALS_DAYS[getNextLevelForRating(srsRec, 'again')]),
      hard: formatIntervalDays(SRS_INTERVALS_DAYS[getNextLevelForRating(srsRec, 'hard')]),
      good: formatIntervalDays(SRS_INTERVALS_DAYS[getNextLevelForRating(srsRec, 'good')])
    };
  }

  function computeNextSrsRecord(srsRec, rating) {
    const nextLevel = getNextLevelForRating(srsRec, rating);
    const days = SRS_INTERVALS_DAYS[nextLevel];
    const now = Date.now();
    return {
      level: nextLevel,
      dueAt: dueTimestampForDays(days),
      lastReviewedAt: now,
      reps: ((srsRec && srsRec.reps) || 0) + 1,
      lapses: ((srsRec && srsRec.lapses) || 0) + (rating === 'again' ? 1 : 0)
    };
  }

  function getCardSrsStatus(srsRec, now = Date.now()) {
    if (!srsRec) {
      return { label: 'Nowa', shortLabel: 'Nowa', badgeClass: 'badge-slate', isDue: true, isMastered: false };
    }
    if ((srsRec.dueAt || 0) <= now) {
      const label = srsRec.lapses > 0 && srsRec.level === 0 ? 'Powtórz dziś' : 'Do powtórki';
      return { label, shortLabel: 'Dziś', badgeClass: 'badge-accent', isDue: true, isMastered: false };
    }
    const days = daysUntilDue(srsRec.dueAt, now);
    const when = days <= 1 ? 'Jutro' : `Za ${days} dni`;
    return { label: `✓ ${when}`, shortLabel: when, badgeClass: 'badge-emerald', isDue: false, isMastered: true };
  }

  function legacyKnownKeyForDeck(deckId) {
    return `flipka_known_${deckId}`;
  }

  function srsKeyForDeck(deckId) {
    return `flipka_srs_${deckId}`;
  }

  const memorySrsMaps = {};

  function getSrsMapForDeck(deckId) {
    try {
      const raw = localStorage.getItem(srsKeyForDeck(deckId));
      if (raw) {
        const parsed = JSON.parse(raw);
        if (parsed && typeof parsed === 'object') {
          memorySrsMaps[deckId] = parsed;
          return parsed;
        }
      }
      // One-time migration from legacy flipka_known_<deckId>
      const legacyRaw = localStorage.getItem(legacyKnownKeyForDeck(deckId));
      if (legacyRaw) {
        const legacyIds = JSON.parse(legacyRaw);
        if (Array.isArray(legacyIds) && legacyIds.length > 0) {
          const migrated = {};
          const now = Date.now();
          const dueAt = dueTimestampForDays(SRS_INTERVALS_DAYS[2]);
          legacyIds.forEach((id) => {
            migrated[String(id)] = { level: 2, dueAt, lastReviewedAt: now, reps: 1, lapses: 0 };
          });
          saveSrsMapForDeck(deckId, migrated);
          return migrated;
        }
      }
    } catch (_) {}

    if (memorySrsMaps[deckId]) return memorySrsMaps[deckId];
    return {};
  }

  function saveSrsMapForDeck(deckId, map) {
    memorySrsMaps[deckId] = map;
    try {
      localStorage.setItem(srsKeyForDeck(deckId), JSON.stringify(map));
    } catch (_) {}
  }

  const DEFAULT_DAILY_NEW_LIMIT = 10;
  const memoryDailyRecords = {};

  function getLocalDateKey(ts = Date.now()) {
    const d = new Date(ts);
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  }

  function dailyKeyForDeck(deckId) {
    return `flipka_daily_${deckId}`;
  }

  function getDailyRecordForDeck(deckId, dateKey = getLocalDateKey()) {
    const empty = { date: dateKey, introducedIds: [], extraQuota: 0 };
    if (!deckId) return empty;
    try {
      const raw = localStorage.getItem(dailyKeyForDeck(deckId));
      if (raw) {
        const parsed = JSON.parse(raw);
        if (parsed && parsed.date === dateKey && Array.isArray(parsed.introducedIds)) {
          const rec = {
            date: dateKey,
            introducedIds: parsed.introducedIds.map(String),
            extraQuota: typeof parsed.extraQuota === 'number' && parsed.extraQuota > 0 ? parsed.extraQuota : 0
          };
          memoryDailyRecords[deckId] = rec;
          return rec;
        }
      }
    } catch (_) {}

    if (memoryDailyRecords[deckId] && memoryDailyRecords[deckId].date === dateKey) {
      return memoryDailyRecords[deckId];
    }
    return empty;
  }

  function saveDailyRecordForDeck(deckId, rec) {
    if (!deckId) return;
    memoryDailyRecords[deckId] = rec;
    try {
      localStorage.setItem(dailyKeyForDeck(deckId), JSON.stringify(rec));
    } catch (_) {}
  }

  function recordNewCardIntroduced(deckId, cardId, now = Date.now()) {
    if (!deckId) return;
    const dateKey = getLocalDateKey(now);
    const rec = getDailyRecordForDeck(deckId, dateKey);
    const idStr = String(cardId);
    if (!rec.introducedIds.includes(idStr)) {
      rec.introducedIds = [...rec.introducedIds, idStr];
      saveDailyRecordForDeck(deckId, rec);
    }
  }

  function addDailyBonusQuota(deckId, delta = 5, now = Date.now()) {
    if (!deckId || delta <= 0) return;
    const dateKey = getLocalDateKey(now);
    const rec = getDailyRecordForDeck(deckId, dateKey);
    rec.extraQuota = (rec.extraQuota || 0) + delta;
    saveDailyRecordForDeck(deckId, rec);
  }

  function clearDailyForDeck(deckId) {
    delete memoryDailyRecords[deckId];
    try {
      localStorage.removeItem(dailyKeyForDeck(deckId));
    } catch (_) {}
  }

  function clearSrsForDeck(deckId) {
    delete memorySrsMaps[deckId];
    clearDailyForDeck(deckId);
    try {
      localStorage.removeItem(srsKeyForDeck(deckId));
      localStorage.removeItem(legacyKnownKeyForDeck(deckId));
    } catch (_) {}
  }

  function getDeckDueSummary(cards, srsMap, deckId, now = Date.now()) {
    const list = Array.isArray(cards) ? cards : [];
    const dueReviews = [];
    const unseenCards = [];
    let masteredCount = 0;

    for (let i = 0; i < list.length; i++) {
      const card = list[i];
      const rec = srsMap[String(card.id)];
      if (!rec) {
        unseenCards.push(card);
      } else if ((rec.dueAt || 0) <= now) {
        dueReviews.push(card);
      } else {
        masteredCount++;
      }
    }

    const baseLimit = typeof state.dailyNewLimit === 'number' && state.dailyNewLimit > 0 ? state.dailyNewLimit : 0;
    const dailyRec = getDailyRecordForDeck(deckId, getLocalDateKey(now));
    const usedNewToday = dailyRec.introducedIds.length;
    const effectiveLimit = baseLimit > 0 ? baseLimit + (dailyRec.extraQuota || 0) : 0;
    const remainingNewQuota = effectiveLimit > 0 ? Math.max(0, effectiveLimit - usedNewToday) : unseenCards.length;
    const newAllowed = effectiveLimit > 0 ? unseenCards.slice(0, remainingNewQuota) : unseenCards;
    const dueCards = dueReviews.concat(newAllowed);
    const limitReached = effectiveLimit > 0 && remainingNewQuota === 0 && unseenCards.length > 0;

    return {
      dueReviews,
      unseenCards,
      newAllowed,
      dueCards,
      dueCount: dueCards.length,
      dueReviewsCount: dueReviews.length,
      newAllowedCount: newAllowed.length,
      unseenTotal: unseenCards.length,
      masteredCount,
      usedNewToday,
      effectiveLimit,
      remainingNewQuota,
      limitReached
    };
  }

  /* ==================== Local Deck Store (IndexedDB + localStorage + memory fallback) ==================== */

  const DeckStore = (() => {
    let dbPromise = null;
    let useFallback = false;
    let memoryFallbackMap = {};

    function openDB() {
      if (useFallback) return Promise.resolve(null);
      if (dbPromise) return dbPromise;
      if (typeof indexedDB === 'undefined') {
        useFallback = true;
        return Promise.resolve(null);
      }

      dbPromise = new Promise((resolve) => {
        try {
          const req = indexedDB.open(DB_NAME, 1);
          req.onupgradeneeded = () => {
            const db = req.result;
            if (!db.objectStoreNames.contains(DB_STORE)) {
              db.createObjectStore(DB_STORE, { keyPath: 'id' });
            }
          };
          req.onsuccess = () => resolve(req.result);
          req.onerror = () => {
            useFallback = true;
            resolve(null);
          };
        } catch (_) {
          useFallback = true;
          resolve(null);
        }
      });
      return dbPromise;
    }

    function readFallbackMap() {
      try {
        const raw = localStorage.getItem(FALLBACK_DECKS_KEY);
        if (!raw) return memoryFallbackMap;
        const parsed = JSON.parse(raw);
        if (parsed && typeof parsed === 'object') {
          memoryFallbackMap = parsed;
          return parsed;
        }
      } catch (_) {}
      return memoryFallbackMap;
    }

    function writeFallbackMap(map) {
      memoryFallbackMap = map;
      try {
        localStorage.setItem(FALLBACK_DECKS_KEY, JSON.stringify(map));
      } catch (_) {}
    }

    async function getAll() {
      const db = await openDB();
      if (!db) {
        return Object.values(readFallbackMap()).sort((a, b) => (a.installedAt || 0) - (b.installedAt || 0));
      }
      return new Promise((resolve, reject) => {
        const tx = db.transaction(DB_STORE, 'readonly');
        const req = tx.objectStore(DB_STORE).getAll();
        req.onsuccess = () => {
          const items = (req.result || []).sort((a, b) => (a.installedAt || 0) - (b.installedAt || 0));
          resolve(items);
        };
        req.onerror = () => reject(req.error);
      });
    }

    async function get(id) {
      const db = await openDB();
      if (!db) {
        const map = readFallbackMap();
        return map[id] || null;
      }
      return new Promise((resolve, reject) => {
        const tx = db.transaction(DB_STORE, 'readonly');
        const req = tx.objectStore(DB_STORE).get(id);
        req.onsuccess = () => resolve(req.result || null);
        req.onerror = () => reject(req.error);
      });
    }

    async function put(record) {
      const db = await openDB();
      if (!db) {
        const map = readFallbackMap();
        map[record.id] = record;
        writeFallbackMap(map);
        return;
      }
      return new Promise((resolve, reject) => {
        const tx = db.transaction(DB_STORE, 'readwrite');
        tx.objectStore(DB_STORE).put(record);
        tx.oncomplete = () => resolve();
        tx.onerror = () => reject(tx.error);
      });
    }

    async function remove(id) {
      const db = await openDB();
      if (!db) {
        const map = readFallbackMap();
        delete map[id];
        writeFallbackMap(map);
        return;
      }
      return new Promise((resolve, reject) => {
        const tx = db.transaction(DB_STORE, 'readwrite');
        tx.objectStore(DB_STORE).delete(id);
        tx.oncomplete = () => resolve();
        tx.onerror = () => reject(tx.error);
      });
    }

    return { getAll, get, put, remove };
  })();

  /* ==================== Application State ==================== */

  const state = {
    screen: 'home', // 'home' | 'catalog' | 'study'
    installedDecks: [],
    catalogDecks: [],
    catalogLoaded: false,
    catalogLoading: false,
    catalogError: '',
    catalogSearch: '',
    busyDeckIds: new Set(),

    // Study state
    activeDeckId: '',
    deck: null,
    srsMap: {}, // { [cardId]: { level, dueAt, lastReviewedAt, reps, lapses } }
    sessionDeferred: new Map(), // cardId -> deferOrder (for "Powtórz" re-queueing within today's session)
    sessionDeferCounter: 0,
    studyView: 'flashcards', // 'flashcards' | 'list'
    filtersOpen: false,
    voiceOpen: false,
    selectedGroup: null,
    groupMode: 'upto',
    category: 'all',
    search: '',
    sort: 'default',
    onlyDue: true,
    currentIndex: 0,
    isFlipped: false,
    revealedCardId: null,
    randomOrder: [],

    // TTS & learning preferences
    rate: 0.9,
    autoplay: false,
    selectedVoiceURI: '',
    voicesByLang: {},
    voices: [],
    dailyNewLimit: DEFAULT_DAILY_NEW_LIMIT, // 0 = unlimited
    notifyDot: true,
    appBadgeMode: 'dot', // 'dot' | 'count'
    lastActiveDateKey: getLocalDateKey(),

    // Pending uninstall target
    pendingUninstallId: null
  };

  /* ==================== DOM References ==================== */

  const el = {
    appFavicon: document.getElementById('app-favicon'),
    screenHome: document.getElementById('screen-home'),
    screenCatalog: document.getElementById('screen-catalog'),
    screenStudy: document.getElementById('screen-study'),

    // Home
    installPwaBtn: document.getElementById('install-pwa-btn'),
    openSettingsBtn: document.getElementById('open-settings-btn'),
    openCatalogBtn: document.getElementById('open-catalog-btn'),
    emptyOpenCatalogBtn: document.getElementById('empty-open-catalog-btn'),
    homeSummary: document.getElementById('home-summary'),
    homeSummaryDecks: document.getElementById('home-summary-decks'),
    homeSummaryProgress: document.getElementById('home-summary-progress'),
    homeEmpty: document.getElementById('home-empty'),
    installedDecksGrid: document.getElementById('installed-decks-grid'),

    // Catalog
    catalogBackBtn: document.getElementById('catalog-back-btn'),
    catalogRefreshBtn: document.getElementById('catalog-refresh-btn'),
    catalogSearchInput: document.getElementById('catalog-search-input'),
    catalogLoading: document.getElementById('catalog-loading'),
    catalogError: document.getElementById('catalog-error'),
    catalogErrorMsg: document.getElementById('catalog-error-msg'),
    catalogRetryBtn: document.getElementById('catalog-retry-btn'),
    catalogEmptySearch: document.getElementById('catalog-empty-search'),
    catalogList: document.getElementById('catalog-list'),

    // Study Header & Drawers
    studyBackBtn: document.getElementById('study-back-btn'),
    studyDeckEmoji: document.getElementById('study-deck-emoji'),
    studyDeckTitle: document.getElementById('study-deck-title'),
    studyDeckSubtitle: document.getElementById('study-deck-subtitle'),
    toggleFiltersBtn: document.getElementById('toggle-filters-btn'),
    activeFiltersBadge: document.getElementById('active-filters-badge'),
    toggleVoiceBtn: document.getElementById('toggle-voice-btn'),
    studySettingsBtn: document.getElementById('study-settings-btn'),
    tabFlashcards: document.getElementById('tab-flashcards'),
    tabList: document.getElementById('tab-list'),
    listCountBadge: document.getElementById('list-count-badge'),

    // Progress strip
    dueTodayCount: document.getElementById('due-today-count'),
    dailyNewSep: document.getElementById('daily-new-sep'),
    dailyNewPill: document.getElementById('daily-new-pill'),
    dailyNewCount: document.getElementById('daily-new-count'),
    knownCount: document.getElementById('known-count'),
    totalFilteredCount: document.getElementById('total-filtered-count'),
    progressBar: document.getElementById('progress-bar'),
    onlyUnlearnedToggle: document.getElementById('only-unlearned-toggle'),

    // Voice panel
    voicePanel: document.getElementById('voice-panel'),
    voiceSelect: document.getElementById('voice-select'),
    ttsWarning: document.getElementById('tts-warning'),
    rateSlider: document.getElementById('rate-slider'),
    rateValue: document.getElementById('rate-value'),
    autoplayToggle: document.getElementById('autoplay-toggle'),

    // Filters panel
    filtersPanel: document.getElementById('filters-panel'),
    searchInput: document.getElementById('search-input'),
    sortSelect: document.getElementById('sort-select'),
    sortOptionGroup: document.getElementById('sort-option-group'),
    categoryRow: document.getElementById('category-row'),
    categoryFilters: document.getElementById('category-filters'),
    groupRow: document.getElementById('group-row'),
    groupLabel: document.getElementById('group-label'),
    groupFilters: document.getElementById('group-filters'),
    groupModeWrapper: document.getElementById('group-mode-wrapper'),
    modeUpto: document.getElementById('mode-upto'),
    modeExact: document.getElementById('mode-exact'),
    groupSubtitle: document.getElementById('group-subtitle'),
    clearFiltersDrawerBtn: document.getElementById('clear-filters-drawer-btn'),
    resetProgressBtn: document.getElementById('reset-progress-btn'),

    // Study Views
    viewFlashcards: document.getElementById('view-flashcards'),
    viewList: document.getElementById('view-list'),
    emptyState: document.getElementById('empty-state'),
    emptyStateIcon: document.getElementById('empty-state-icon'),
    emptyStateTitle: document.getElementById('empty-state-title'),
    emptyStateDesc: document.getElementById('empty-state-desc'),
    bonusNewBtn: document.getElementById('bonus-new-btn'),
    clearFiltersBtn: document.getElementById('clear-filters-btn'),
    cardStage: document.getElementById('card-stage'),
    cardCounter: document.getElementById('card-counter'),
    flashcard: document.getElementById('flashcard'),
    frontRank: document.getElementById('front-rank'),
    frontGroup: document.getElementById('front-group'),
    frontCategory: document.getElementById('front-category'),
    frontSrsBadge: document.getElementById('front-srs-badge'),
    frontPrompt: document.getElementById('front-prompt'),
    frontName: document.getElementById('front-name'),
    frontTtsActions: document.getElementById('front-tts-actions'),
    frontSpeakBtn: document.getElementById('front-speak-btn'),
    frontSlowBtn: document.getElementById('front-slow-btn'),
    backNameSmall: document.getElementById('back-name-small'),
    backGroup: document.getElementById('back-group'),
    backLabel: document.getElementById('back-label'),
    backPhonetic: document.getElementById('back-phonetic'),
    backHint: document.getElementById('back-hint'),
    backDesc: document.getElementById('back-desc'),
    tipBox: document.getElementById('tip-box'),
    tipTitle: document.getElementById('tip-title'),
    backTip: document.getElementById('back-tip'),
    backTtsActions: document.getElementById('back-tts-actions'),
    backSpeakBtn: document.getElementById('back-speak-btn'),
    backSlowBtn: document.getElementById('back-slow-btn'),
    prevBtn: document.getElementById('prev-btn'),
    flipBtn: document.getElementById('flip-btn'),
    nextBtn: document.getElementById('next-btn'),
    rateAgainBtn: document.getElementById('rate-again-btn'),
    rateHardBtn: document.getElementById('rate-hard-btn'),
    rateGoodBtn: document.getElementById('rate-good-btn'),
    rateAgainInterval: document.getElementById('rate-again-interval'),
    rateHardInterval: document.getElementById('rate-hard-interval'),
    rateGoodInterval: document.getElementById('rate-good-interval'),
    thGroup: document.getElementById('th-group'),
    listTbody: document.getElementById('list-tbody'),
    listEmpty: document.getElementById('list-empty'),

    // Toast & Modals
    toast: document.getElementById('toast'),
    resetModal: document.getElementById('reset-modal'),
    cancelResetBtn: document.getElementById('cancel-reset-btn'),
    confirmResetBtn: document.getElementById('confirm-reset-btn'),
    uninstallModal: document.getElementById('uninstall-modal'),
    uninstallModalTitle: document.getElementById('uninstall-modal-title'),
    uninstallModalDesc: document.getElementById('uninstall-modal-desc'),
    uninstallClearProgress: document.getElementById('uninstall-clear-progress'),
    cancelUninstallBtn: document.getElementById('cancel-uninstall-btn'),
    confirmUninstallBtn: document.getElementById('confirm-uninstall-btn'),
    settingsModal: document.getElementById('settings-modal'),
    closeSettingsBtn: document.getElementById('close-settings-btn'),
    closeSettingsXBtn: document.getElementById('close-settings-x-btn'),
    dailyLimitPresets: document.getElementById('daily-limit-presets'),
    dailyLimitInput: document.getElementById('daily-limit-input'),
    notifyDotToggle: document.getElementById('notify-dot-toggle'),
    badgeModeRow: document.getElementById('badge-mode-row'),
    badgeModeDot: document.getElementById('badge-mode-dot'),
    badgeModeCount: document.getElementById('badge-mode-count'),
    badgePermissionRow: document.getElementById('badge-permission-row'),
    badgePermissionStatus: document.getElementById('badge-permission-status'),
    requestBadgePermBtn: document.getElementById('request-badge-perm-btn')
  };

  /* ==================== Toast ==================== */

  let toastTimer = null;
  function showToast(msg) {
    el.toast.textContent = msg;
    el.toast.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.toast.classList.remove('show'), 2400);
  }

  /* ==================== Preferences ==================== */

  function loadPrefs() {
    try {
      const raw = localStorage.getItem(PREFS_KEY);
      if (!raw) return;
      const p = JSON.parse(raw);
      if (typeof p.rate === 'number' && p.rate >= 0.6 && p.rate <= 1.2) {
        state.rate = p.rate;
        el.rateSlider.value = String(p.rate);
        el.rateValue.textContent = `${p.rate.toFixed(2)}x`;
      }
      if (typeof p.autoplay === 'boolean') {
        state.autoplay = p.autoplay;
        el.autoplayToggle.checked = p.autoplay;
      }
      if (p.voicesByLang && typeof p.voicesByLang === 'object') {
        state.voicesByLang = p.voicesByLang;
      }
      if (typeof p.dailyNewLimit === 'number' && Number.isFinite(p.dailyNewLimit) && p.dailyNewLimit >= 0) {
        state.dailyNewLimit = Math.min(999, Math.floor(p.dailyNewLimit));
      }
      if (typeof p.notifyDot === 'boolean') {
        state.notifyDot = p.notifyDot;
      }
      if (p.appBadgeMode === 'dot' || p.appBadgeMode === 'count') {
        state.appBadgeMode = p.appBadgeMode;
      }
    } catch (_) {}
  }

  function savePrefs() {
    try {
      localStorage.setItem(PREFS_KEY, JSON.stringify({
        rate: state.rate,
        autoplay: state.autoplay,
        voicesByLang: state.voicesByLang,
        dailyNewLimit: state.dailyNewLimit,
        notifyDot: state.notifyDot,
        appBadgeMode: state.appBadgeMode
      }));
    } catch (_) {}
  }

  /* ==================== Notification Dot & PWA App Badge ==================== */

  let baseDocumentTitle = 'Flipka — proste fiszki offline';
  let cachedDotFaviconHref = null;
  let faviconDotApplied = false;

  function computeTotalDueAllDecks(now = Date.now()) {
    let totalDue = 0;
    (state.installedDecks || []).forEach((rec) => {
      const deck = rec && rec.deck;
      if (!deck || !Array.isArray(deck.cards)) return;
      const srsMap = getSrsMapForDeck(deck.id);
      const summary = getDeckDueSummary(deck.cards, srsMap, deck.id, now);
      totalDue += summary.dueCount;
    });
    return totalDue;
  }

  function applyDocumentTitle(totalDue = null) {
    const due = totalDue !== null ? totalDue : computeTotalDueAllDecks();
    const prefix = state.notifyDot && due > 0 ? '● ' : '';
    document.title = `${prefix}${baseDocumentTitle}`;
  }

  function updateFaviconBadge(showDot) {
    if (!el.appFavicon) return;
    if (!showDot) {
      if (faviconDotApplied) {
        el.appFavicon.href = './icon-192.png';
        faviconDotApplied = false;
      }
      return;
    }

    if (cachedDotFaviconHref) {
      el.appFavicon.href = cachedDotFaviconHref;
      faviconDotApplied = true;
      return;
    }

    try {
      const img = new Image();
      img.crossOrigin = 'anonymous';
      img.onload = () => {
        try {
          const size = 64;
          const canvas = document.createElement('canvas');
          canvas.width = size;
          canvas.height = size;
          const ctx = canvas.getContext('2d');
          ctx.drawImage(img, 0, 0, size, size);

          // Draw crisp red notification dot in top-right corner
          const cx = size - 13;
          const cy = 13;
          ctx.beginPath();
          ctx.arc(cx, cy, 12, 0, Math.PI * 2);
          ctx.fillStyle = '#0b1120';
          ctx.fill();

          ctx.beginPath();
          ctx.arc(cx, cy, 9, 0, Math.PI * 2);
          ctx.fillStyle = '#f43f5e';
          ctx.fill();

          cachedDotFaviconHref = canvas.toDataURL('image/png');
          if (state.notifyDot && computeTotalDueAllDecks() > 0) {
            el.appFavicon.href = cachedDotFaviconHref;
            faviconDotApplied = true;
          }
        } catch (_) {}
      };
      img.src = './icon-192.png';
    } catch (_) {}
  }

  function updateNotificationBadges(knownTotalDue = null) {
    const totalDue = knownTotalDue !== null ? knownTotalDue : computeTotalDueAllDecks();
    const showDot = Boolean(state.notifyDot && totalDue > 0);

    applyDocumentTitle(totalDue);
    updateFaviconBadge(showDot);

    if (typeof navigator !== 'undefined' && typeof navigator.setAppBadge === 'function') {
      try {
        if (!showDot) {
          if (typeof navigator.clearAppBadge === 'function') {
            navigator.clearAppBadge().catch(() => {});
          } else {
            navigator.setAppBadge(0).catch(() => {});
          }
        } else if (state.appBadgeMode === 'count') {
          navigator.setAppBadge(totalDue).catch(() => {});
        } else {
          navigator.setAppBadge().catch(() => {});
        }
      } catch (_) {}
    }
  }

  /* ==================== PWA Service Worker & Install Prompt ==================== */

  if ('serviceWorker' in navigator && (location.protocol === 'https:' || location.hostname === 'localhost')) {
    window.addEventListener('load', () => {
      navigator.serviceWorker.register('./sw.js').catch(() => {});
    });
  }

  let deferredPrompt = null;
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredPrompt = e;
    el.installPwaBtn.classList.remove('hidden');
  });

  el.installPwaBtn.addEventListener('click', async () => {
    if (!deferredPrompt) return;
    deferredPrompt.prompt();
    const choice = await deferredPrompt.userChoice;
    if (choice && choice.outcome === 'accepted') showToast('Flipka została zainstalowana!');
    deferredPrompt = null;
    el.installPwaBtn.classList.add('hidden');
  });

  window.addEventListener('appinstalled', () => el.installPwaBtn.classList.add('hidden'));

  /* ==================== Speech Synthesis ==================== */

  const hasTTS = typeof window !== 'undefined' && 'speechSynthesis' in window && typeof SpeechSynthesisUtterance !== 'undefined';

  function isDeckTtsEnabled() {
    return !state.deck || state.deck.tts !== false;
  }

  function activeLang() {
    return (state.deck && state.deck.lang) ? state.deck.lang : 'pl-PL';
  }

  function getCardSpeakText(card) {
    if (!card) return '';
    if (card.tts) return card.tts;
    if (state.deck && state.deck.ttsSide === 'back') return card.back || card.front || '';
    return card.front || '';
  }

  let activeSpeakingBtn = null;
  function stopSpeaking() {
    if (hasTTS) {
      try { window.speechSynthesis.cancel(); } catch (_) {}
    }
    if (activeSpeakingBtn) {
      activeSpeakingBtn.classList.remove('speaking-pulse');
      activeSpeakingBtn = null;
    }
  }

  function populateVoices() {
    if (!hasTTS) {
      el.voiceSelect.classList.add('hidden');
      el.ttsWarning.textContent = 'Przeglądarka nie obsługuje syntezatora mowy.';
      el.ttsWarning.classList.remove('hidden');
      return;
    }

    const langCode = activeLang().toLowerCase();
    const langPrefix = langCode.split('-')[0];
    const allVoices = window.speechSynthesis.getVoices() || [];
    const matching = allVoices.filter((v) => (v.lang || '').toLowerCase().startsWith(langPrefix));

    state.voices = matching.length > 0 ? matching : allVoices;
    el.voiceSelect.innerHTML = '';

    if (state.voices.length === 0) {
      const opt = document.createElement('option');
      opt.value = '';
      opt.textContent = `Domyślny syntezator (${activeLang()})`;
      el.voiceSelect.appendChild(opt);
      el.ttsWarning.classList.add('hidden');
      return;
    }

    if (matching.length === 0) {
      el.ttsWarning.textContent = `Brak głosu ${activeLang()} — używam domyślnego.`;
      el.ttsWarning.classList.remove('hidden');
    } else {
      el.ttsWarning.classList.add('hidden');
    }

    state.voices.forEach((voice) => {
      const opt = document.createElement('option');
      opt.value = voice.voiceURI;
      opt.textContent = `${voice.name} (${voice.lang})`;
      el.voiceSelect.appendChild(opt);
    });

    const savedForLang = state.voicesByLang[langPrefix] || '';
    if (savedForLang && state.voices.some((v) => v.voiceURI === savedForLang)) {
      state.selectedVoiceURI = savedForLang;
    } else if (!state.selectedVoiceURI || !state.voices.some((v) => v.voiceURI === state.selectedVoiceURI)) {
      const preferred = matching.find((v) => /google|paulina|zosia|marek|polski|samantha|daniel/i.test(v.name)) || matching[0] || state.voices[0];
      if (preferred) state.selectedVoiceURI = preferred.voiceURI;
    }
    el.voiceSelect.value = state.selectedVoiceURI;
  }

  function speakText(text, slow = false, triggerBtn = null) {
    if (!hasTTS) {
      showToast('Syntezator mowy jest niedostępny w tej przeglądarce.');
      return;
    }
    if (!text) return;
    try {
      stopSpeaking();
      const utter = new SpeechSynthesisUtterance(text);
      utter.lang = activeLang();
      utter.rate = slow ? Math.max(0.55, state.rate * 0.72) : state.rate;
      utter.pitch = 1.0;

      if (state.selectedVoiceURI) {
        const found = state.voices.find((v) => v.voiceURI === state.selectedVoiceURI);
        if (found) utter.voice = found;
      }
      if (triggerBtn) {
        activeSpeakingBtn = triggerBtn;
        triggerBtn.classList.add('speaking-pulse');
        const clearPulse = () => {
          triggerBtn.classList.remove('speaking-pulse');
          if (activeSpeakingBtn === triggerBtn) activeSpeakingBtn = null;
        };
        utter.onend = clearPulse;
        utter.onerror = clearPulse;
      }
      window.speechSynthesis.speak(utter);
    } catch (_) {
      showToast('Nie udało się odtworzyć głosu.');
    }
  }

  if (hasTTS && typeof window.speechSynthesis.onvoiceschanged !== 'undefined') {
    window.speechSynthesis.onvoiceschanged = populateVoices;
  }

  /* ==================== Screen Routing ==================== */

  function setScreen(screenName, { updateHash = true, deckId = '' } = {}) {
    stopSpeaking();
    state.screen = screenName;

    el.screenHome.classList.toggle('hidden', screenName !== 'home');
    el.screenCatalog.classList.toggle('hidden', screenName !== 'catalog');
    el.screenStudy.classList.toggle('hidden', screenName !== 'study');

    if (updateHash) {
      let targetHash = '';
      if (screenName === 'catalog') targetHash = '#catalog';
      else if (screenName === 'study' && deckId) targetHash = `#deck/${encodeURIComponent(deckId)}`;
      try {
        if (window.location.hash !== targetHash) {
          if (targetHash) {
            window.location.hash = targetHash;
          } else {
            history.pushState(null, '', window.location.pathname + window.location.search);
          }
        }
      } catch (_) {}
    }

    if (screenName === 'home') {
      baseDocumentTitle = 'Flipka — proste fiszki offline';
      renderHome();
    } else if (screenName === 'catalog') {
      baseDocumentTitle = 'Dostępne talie — Flipka';
      renderCatalog();
    } else if (screenName === 'study' && state.deck) {
      baseDocumentTitle = `${state.deck.title} — Flipka`;
    }
    applyDocumentTitle();

    window.scrollTo({ top: 0, behavior: 'instant' });
  }

  function applyHashRoute() {
    const hash = window.location.hash || '';
    if (hash === '#catalog') {
      openCatalog({ updateHash: false });
      return;
    }
    if (hash.startsWith('#deck/')) {
      const deckId = decodeURIComponent(hash.slice('#deck/'.length));
      const found = state.installedDecks.find((r) => r.id === deckId);
      if (found) {
        openDeck(found.id, { updateHash: false });
        return;
      }
    }
    setScreen('home', { updateHash: false });
  }

  window.addEventListener('hashchange', applyHashRoute);

  /* ==================== Deck Install / Update / Uninstall ==================== */

  async function reloadInstalledDecks() {
    state.installedDecks = await DeckStore.getAll();
  }

  function getInstalledRecord(deckId) {
    return state.installedDecks.find((r) => r.id === deckId) || null;
  }

  function syncActiveDeckData(updatedDeck) {
    if (!updatedDeck || state.activeDeckId !== updatedDeck.id) return;
    const prevFiltered = getFilteredCards();
    const prevCard = prevFiltered[state.currentIndex];
    const prevCardId = prevCard ? prevCard.id : null;

    state.deck = updatedDeck;

    // Keep existing random order intact and append any newly added cards shuffled
    const existingOrderSet = new Set(state.randomOrder);
    const validIds = new Set((updatedDeck.cards || []).map((c) => c.id));
    state.randomOrder = state.randomOrder.filter((id) => validIds.has(id));
    const newIds = (updatedDeck.cards || []).map((c) => c.id).filter((id) => !existingOrderSet.has(id));
    for (let i = newIds.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [newIds[i], newIds[j]] = [newIds[j], newIds[i]];
    }
    state.randomOrder.push(...newIds);

    if (prevCardId !== null) {
      const nextFiltered = getFilteredCards();
      const keptIdx = nextFiltered.findIndex((c) => c.id === prevCardId);
      if (keptIdx >= 0) state.currentIndex = keptIdx;
    }

    if (state.screen === 'study') renderStudy();
  }

  async function downloadAndInstallDeck(meta, { isUpdate = false } = {}) {
    if (!meta || !meta.id || !meta.file) return false;
    state.busyDeckIds.add(meta.id);
    if (state.screen === 'catalog') renderCatalog();
    if (state.screen === 'home') renderHome();

    try {
      const sep = meta.file.includes('?') ? '&' : '?';
      const url = `${meta.file}${sep}t=${Date.now()}`;
      const res = await fetch(url, { cache: 'no-store' });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const deck = await res.json();
      if (!deck || typeof deck !== 'object' || !Array.isArray(deck.cards)) {
        throw new Error('Nieprawidłowy format pliku talii');
      }
      if (!deck.id) deck.id = meta.id;
      if (!deck.title) deck.title = meta.title || meta.id;

      const existing = await DeckStore.get(deck.id);
      const now = Date.now();
      const record = {
        id: deck.id,
        file: meta.file,
        installedAt: existing ? existing.installedAt : now,
        updatedAt: now,
        deck
      };

      await DeckStore.put(record);
      await reloadInstalledDecks();

      if (state.activeDeckId === deck.id) {
        syncActiveDeckData(deck);
      }

      updateNotificationBadges();
      showToast(isUpdate ? `Zaktualizowano: ${deck.title}` : `Zainstalowano: ${deck.title}`);
      return true;
    } catch (err) {
      const offline = typeof navigator !== 'undefined' && navigator.onLine === false;
      showToast(offline
        ? 'Brak połączenia z internetem — nie udało się pobrać talii.'
        : `Nie udało się pobrać talii (${err.message}).`);
      return false;
    } finally {
      state.busyDeckIds.delete(meta.id);
      if (state.screen === 'catalog') renderCatalog();
      if (state.screen === 'home') renderHome();
    }
  }

  let autoSyncRunning = false;
  let lastAutoSyncAt = 0;
  const AUTO_SYNC_COOLDOWN_MS = 5 * 60 * 1000;

  async function autoUpdateInstalledDecks({ force = false } = {}) {
    if (autoSyncRunning) return;
    if (typeof navigator !== 'undefined' && navigator.onLine === false) return;
    if (!state.installedDecks || state.installedDecks.length === 0) return;

    const now = Date.now();
    if (!force && now - lastAutoSyncAt < AUTO_SYNC_COOLDOWN_MS) return;

    autoSyncRunning = true;
    lastAutoSyncAt = now;

    try {
      const snapshot = state.installedDecks.slice();
      const updatedDecks = [];

      for (const rec of snapshot) {
        if (!rec || !rec.id || !rec.file || state.busyDeckIds.has(rec.id)) continue;
        try {
          const sep = rec.file.includes('?') ? '&' : '?';
          const res = await fetch(`${rec.file}${sep}t=${Date.now()}`, { cache: 'no-store' });
          if (!res.ok) continue;
          const deck = await res.json();
          if (!deck || typeof deck !== 'object' || !Array.isArray(deck.cards)) continue;
          if (!deck.id) deck.id = rec.id;
          if (!deck.title) deck.title = (rec.deck && rec.deck.title) || rec.id;

          if (JSON.stringify(deck) === JSON.stringify(rec.deck)) continue;

          // Make sure deck wasn't uninstalled while fetching
          const latest = await DeckStore.get(rec.id);
          if (!latest) continue;

          await DeckStore.put({
            id: deck.id,
            file: rec.file,
            installedAt: latest.installedAt || Date.now(),
            updatedAt: Date.now(),
            deck
          });
          updatedDecks.push(deck);
        } catch (_) {
          // Silent fallback: keep offline copy
        }
      }

      if (updatedDecks.length > 0) {
        await reloadInstalledDecks();
        updatedDecks.forEach((deck) => {
          if (state.activeDeckId === deck.id) syncActiveDeckData(deck);
        });
        if (state.screen === 'home') renderHome();
        if (state.screen === 'catalog') renderCatalog();

        showToast(updatedDecks.length === 1
          ? `Zaktualizowano w tle: ${updatedDecks[0].title}`
          : `Zaktualizowano w tle: ${pluralPl(updatedDecks.length, 'talię', 'talie', 'talii')}`);
      }
    } finally {
      autoSyncRunning = false;
    }
  }

  function promptUninstallDeck(deckId) {
    const rec = getInstalledRecord(deckId);
    if (!rec) return;
    state.pendingUninstallId = deckId;
    el.uninstallModalTitle.textContent = `Usunąć „${rec.deck.title}”?`;
    el.uninstallModalDesc.textContent = 'Talia zostanie usunięta z pamięci urządzenia. Zawsze możesz ją zainstalować ponownie z katalogu online.';
    el.uninstallClearProgress.checked = false;
    el.uninstallModal.classList.remove('hidden');
  }

  async function confirmUninstallDeck() {
    const deckId = state.pendingUninstallId;
    if (!deckId) return;
    const rec = getInstalledRecord(deckId);
    const title = rec ? rec.deck.title : deckId;
    const clearProg = el.uninstallClearProgress.checked;

    await DeckStore.remove(deckId);
    if (clearProg) clearSrsForDeck(deckId);
    await reloadInstalledDecks();

    if (state.activeDeckId === deckId) {
      state.activeDeckId = '';
      state.deck = null;
    }

    state.pendingUninstallId = null;
    el.uninstallModal.classList.add('hidden');
    updateNotificationBadges();
    showToast(`Usunięto talię: ${title}`);

    if (state.screen === 'catalog') renderCatalog();
    else setScreen('home');
  }

  /* ==================== SCREEN 1: HOME (MOJE TALIE) ==================== */

  function renderHome() {
    const decks = state.installedDecks;

    if (decks.length === 0) {
      el.homeSummary.classList.add('hidden');
      el.installedDecksGrid.classList.add('hidden');
      el.homeEmpty.classList.remove('hidden');
      updateNotificationBadges(0);
      return;
    }

    el.homeEmpty.classList.add('hidden');
    el.homeSummary.classList.remove('hidden');
    el.installedDecksGrid.classList.remove('hidden');

    const now = Date.now();
    let totalDueAll = 0;
    let totalCardsAll = 0;

    el.installedDecksGrid.innerHTML = '';

    decks.forEach((rec) => {
      const deck = rec.deck;
      const cards = Array.isArray(deck.cards) ? deck.cards : [];
      const total = cards.length;
      const srsMap = getSrsMapForDeck(deck.id);
      const summary = getDeckDueSummary(cards, srsMap, deck.id, now);
      const dueToday = summary.dueCount;
      const scheduled = summary.masteredCount;
      const pct = total > 0 ? Math.round((scheduled / total) * 100) : 0;
      const isBusy = state.busyDeckIds.has(deck.id);

      totalDueAll += dueToday;
      totalCardsAll += total;

      const card = document.createElement('article');
      card.className = 'deck-card';
      card.setAttribute('role', 'button');
      card.setAttribute('tabindex', '0');
      card.setAttribute('aria-label', `Otwórz talię ${deck.title}`);
      card.dataset.deckId = deck.id;

      card.innerHTML = `
        <div class="deck-card-top">
          <div class="deck-card-identity">
            <span class="deck-emoji" aria-hidden="true">${escapeHtml(deck.emoji || '🃏')}</span>
            <div class="title-group">
              <h3 class="deck-card-title">${escapeHtml(deck.title)}</h3>
              ${deck.subtitle ? `<p class="deck-card-sub">${escapeHtml(deck.subtitle)}</p>` : ''}
            </div>
          </div>
          <div class="deck-card-actions">
            <button type="button" class="card-icon-btn" data-home-action="update" data-id="${escapeHtml(deck.id)}" title="Aktualizuj talię z internetu" aria-label="Aktualizuj talię" ${isBusy ? 'disabled' : ''}>${isBusy ? '…' : '↻'}</button>
            <button type="button" class="card-icon-btn danger" data-home-action="uninstall" data-id="${escapeHtml(deck.id)}" title="Usuń talię z urządzenia" aria-label="Usuń talię" ${isBusy ? 'disabled' : ''}>🗑</button>
          </div>
        </div>

        <div class="deck-meta-row">
          <span class="badge badge-slate tabular">${escapeHtml(pluralPl(total, 'fiszka', 'fiszki', 'fiszek'))}</span>
          ${deck.lang ? `<span class="badge badge-sky">${escapeHtml(formatLangBadge(deck.lang))}</span>` : ''}
          ${dueToday === 0 && total > 0
            ? (summary.limitReached
              ? `<span class="badge badge-emerald">✓ Limit dzienny ukończony</span>`
              : `<span class="badge badge-emerald">✓ Wszystko na dziś</span>`)
            : `<span class="badge badge-accent tabular">Do nauki dziś: ${dueToday}</span>`
          }
        </div>

        <div class="deck-progress-block">
          <div class="deck-progress-text tabular">
            <span>Utrwalone: <strong>${scheduled}</strong> / ${total}</span>
            <span>${pct}%</span>
          </div>
          <div class="progress-track">
            <div class="progress-fill" style="width: ${pct}%;"></div>
          </div>
        </div>
      `;

      card.addEventListener('click', (e) => {
        if (e.target.closest('button[data-home-action]')) return;
        openDeck(deck.id);
      });
      card.addEventListener('keydown', (e) => {
        if (e.target.closest('button')) return;
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          openDeck(deck.id);
        }
      });

      el.installedDecksGrid.appendChild(card);
    });

    const addTile = document.createElement('button');
    addTile.type = 'button';
    addTile.className = 'add-deck-tile';
    addTile.innerHTML = `
      <span class="tile-plus" aria-hidden="true">+</span>
      <span style="font-size: 0.9rem; font-weight: 600;">Dodaj kolejną talię</span>
      <span style="font-size: 0.77rem; color: var(--muted);">Przeglądaj katalog online</span>
    `;
    addTile.addEventListener('click', () => openCatalog());
    el.installedDecksGrid.appendChild(addTile);

    const limitTag = state.dailyNewLimit > 0 ? ` • limit nowych: ${state.dailyNewLimit}/dzień` : '';
    el.homeSummaryDecks.textContent = `Zainstalowane: ${pluralPl(decks.length, 'talia', 'talie', 'talii')}${limitTag}`;
    el.homeSummaryProgress.textContent = totalDueAll > 0
      ? `Do nauki dziś: ${totalDueAll} / ${totalCardsAll}`
      : `✓ Wszystko zrobione na dziś (${totalCardsAll})`;

    updateNotificationBadges(totalDueAll);
  }

  el.installedDecksGrid.addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-home-action]');
    if (!btn) return;
    e.stopPropagation();
    const action = btn.dataset.homeAction;
    const deckId = btn.dataset.id;
    const rec = getInstalledRecord(deckId);
    if (!rec) return;

    if (action === 'uninstall') {
      promptUninstallDeck(deckId);
    } else if (action === 'update') {
      downloadAndInstallDeck({ id: rec.id, file: rec.file, title: rec.deck.title }, { isUpdate: true });
    }
  });

  /* ==================== SCREEN 2: CATALOG (DOSTĘPNE TALIE) ==================== */

  function openCatalog({ updateHash = true } = {}) {
    state.catalogSearch = '';
    el.catalogSearchInput.value = '';
    setScreen('catalog', { updateHash });
    fetchCatalog();
  }

  async function fetchCatalog() {
    state.catalogLoading = true;
    state.catalogError = '';
    el.catalogRefreshBtn.disabled = true;
    renderCatalog();

    try {
      const res = await fetch(`./decks/index.json?t=${Date.now()}`, { cache: 'no-store' });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data = await res.json();
      if (!data || !Array.isArray(data.decks)) {
        throw new Error('Nieprawidłowy format katalogu decks/index.json');
      }
      state.catalogDecks = data.decks;
      state.catalogLoaded = true;
    } catch (err) {
      state.catalogLoaded = false;
      const offline = typeof navigator !== 'undefined' && navigator.onLine === false;
      state.catalogError = offline
        ? 'Jesteś obecnie offline. Połącz się z internetem, aby przeglądać i instalować nowe talie.'
        : `Nie udało się pobrać listy dostępnych talii (${err.message}). Sprawdź połączenie z internetem i spróbuj ponownie.`;
    } finally {
      state.catalogLoading = false;
      el.catalogRefreshBtn.disabled = false;
      renderCatalog();
    }
  }

  function renderCatalog() {
    el.catalogLoading.classList.toggle('hidden', !state.catalogLoading);
    el.catalogError.classList.toggle('hidden', state.catalogLoading || !state.catalogError);
    el.catalogEmptySearch.classList.add('hidden');

    if (state.catalogLoading) {
      el.catalogList.classList.add('hidden');
      return;
    }

    if (state.catalogError) {
      el.catalogErrorMsg.textContent = state.catalogError;
      el.catalogList.classList.add('hidden');
      return;
    }

    const q = state.catalogSearch.trim().toLowerCase();
    const filtered = state.catalogDecks.filter((meta) => {
      if (!q) return true;
      const hay = `${meta.title || ''} ${meta.subtitle || ''} ${meta.lang || ''} ${(meta.tags || []).join(' ')}`.toLowerCase();
      return hay.includes(q);
    });

    if (filtered.length === 0) {
      el.catalogList.classList.add('hidden');
      el.catalogEmptySearch.classList.remove('hidden');
      return;
    }

    el.catalogList.classList.remove('hidden');
    el.catalogList.innerHTML = '';

    filtered.forEach((meta) => {
      const installed = getInstalledRecord(meta.id);
      const isBusy = state.busyDeckIds.has(meta.id);
      const cardCount = typeof meta.cardCount === 'number'
        ? meta.cardCount
        : (installed && Array.isArray(installed.deck.cards) ? installed.deck.cards.length : null);

      const item = document.createElement('div');
      item.className = 'catalog-item';

      item.innerHTML = `
        <div class="catalog-item-info">
          <span class="deck-emoji" aria-hidden="true">${escapeHtml(meta.emoji || '🃏')}</span>
          <div class="title-group" style="flex: 1;">
            <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap;">
              <h3 class="deck-card-title">${escapeHtml(meta.title || meta.id)}</h3>
              ${installed ? `<span class="badge badge-emerald">✓ Zainstalowana</span>` : ''}
            </div>
            ${meta.subtitle ? `<p class="deck-card-sub" style="margin-top: 4px;">${escapeHtml(meta.subtitle)}</p>` : ''}
            <div class="deck-meta-row" style="margin-top: 8px;">
              ${cardCount !== null ? `<span class="badge badge-slate tabular">${escapeHtml(pluralPl(cardCount, 'fiszka', 'fiszki', 'fiszek'))}</span>` : ''}
              ${meta.lang ? `<span class="badge badge-sky">${escapeHtml(formatLangBadge(meta.lang))}</span>` : ''}
            </div>
          </div>
        </div>

        <div class="catalog-item-actions">
          ${installed
            ? `
              <button type="button" class="btn btn-sm btn-primary" data-cat-action="open" data-id="${escapeHtml(meta.id)}" ${isBusy ? 'disabled' : ''}>Otwórz</button>
              <button type="button" class="btn btn-sm btn-secondary" data-cat-action="update" data-id="${escapeHtml(meta.id)}" title="Pobierz najnowszą wersję" ${isBusy ? 'disabled' : ''}>${isBusy ? 'Aktualizuję…' : '↻ Aktualizuj'}</button>
              <button type="button" class="btn btn-sm btn-rose" data-cat-action="uninstall" data-id="${escapeHtml(meta.id)}" ${isBusy ? 'disabled' : ''}>Usuń</button>
            `
            : `
              <button type="button" class="btn btn-sm btn-primary" data-cat-action="install" data-id="${escapeHtml(meta.id)}" ${isBusy ? 'disabled' : ''}>${isBusy ? 'Pobieranie…' : '↓ Zainstaluj'}</button>
            `
          }
        </div>
      `;

      el.catalogList.appendChild(item);
    });
  }

  el.catalogList.addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-cat-action]');
    if (!btn) return;
    const action = btn.dataset.catAction;
    const deckId = btn.dataset.id;
    const meta = state.catalogDecks.find((d) => d.id === deckId);

    if (action === 'open') {
      openDeck(deckId);
    } else if (action === 'install' && meta) {
      downloadAndInstallDeck(meta, { isUpdate: false });
    } else if (action === 'update' && meta) {
      downloadAndInstallDeck(meta, { isUpdate: true });
    } else if (action === 'uninstall') {
      promptUninstallDeck(deckId);
    }
  });

  /* ==================== SCREEN 3: STUDY (NAUKA TALII + SRS) ==================== */

  function openDeck(deckId, { updateHash = true } = {}) {
    const rec = getInstalledRecord(deckId);
    if (!rec) {
      setScreen('home', { updateHash });
      return;
    }

    state.activeDeckId = rec.id;
    state.deck = rec.deck;
    state.srsMap = getSrsMapForDeck(rec.id);
    state.sessionDeferred = new Map();
    state.sessionDeferCounter = 0;
    state.studyView = 'flashcards';
    state.filtersOpen = false;
    state.voiceOpen = false;
    state.selectedGroup = null;
    state.groupMode = 'upto';
    state.category = 'all';
    state.search = '';
    state.sort = 'default';
    state.onlyDue = true;
    state.currentIndex = 0;
    state.isFlipped = false;
    state.revealedCardId = null;

    el.searchInput.value = '';
    el.sortSelect.value = 'default';
    el.onlyUnlearnedToggle.checked = true;

    try { localStorage.setItem(LAST_DECK_KEY, rec.id); } catch (_) {}

    shuffleIds();
    populateVoices();

    setScreen('study', { updateHash, deckId: rec.id });
    renderStudy();
  }

  function shuffleIds() {
    const cards = (state.deck && state.deck.cards) || [];
    const ids = cards.map((c) => c.id);
    for (let i = ids.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [ids[i], ids[j]] = [ids[j], ids[i]];
    }
    state.randomOrder = ids;
  }

  function getDeckGroupMeta() {
    if (!state.deck || !Array.isArray(state.deck.cards)) {
      return { values: [], isNumeric: false, supportsCumulative: false };
    }
    const seen = [];
    const seenSet = new Set();
    let allNumbers = true;

    state.deck.cards.forEach((c) => {
      if (c.group !== undefined && c.group !== null && c.group !== '') {
        if (typeof c.group !== 'number') allNumbers = false;
        if (!seenSet.has(c.group)) {
          seenSet.add(c.group);
          seen.push(c.group);
        }
      }
    });

    if (seen.length === 0) {
      return { values: [], isNumeric: false, supportsCumulative: false };
    }

    if (allNumbers) {
      seen.sort((a, b) => a - b);
    }

    const supportsCumulative = allNumbers && (
      state.deck.groupCumulative === true || Boolean(state.deck.groupCumulativeLabel)
    );

    return { values: seen, isNumeric: allNumbers, supportsCumulative };
  }

  function formatGroupValue(val) {
    const titles = (state.deck && state.deck.groupTitles) || {};
    if (typeof val === 'number') {
      const prefix = (state.deck && state.deck.groupPrefix) || 'Grupa';
      return `${prefix} ${val}`;
    }
    return titles[String(val)] || String(val);
  }

  function getBaseFilteredCards() {
    if (!state.deck || !Array.isArray(state.deck.cards)) return [];
    const groupMeta = getDeckGroupMeta();
    const q = state.search.trim().toLowerCase();

    const list = state.deck.cards.filter((card) => {
      if (state.selectedGroup !== null && card.group !== undefined && card.group !== null) {
        if (groupMeta.supportsCumulative && state.groupMode === 'upto') {
          if (card.group > state.selectedGroup) return false;
        } else {
          if (card.group !== state.selectedGroup) return false;
        }
      } else if (state.selectedGroup !== null) {
        return false;
      }

      if (state.category !== 'all' && card.category !== state.category) return false;

      if (q) {
        const hay = `${card.front || ''} ${card.back || ''} ${card.desc || ''} ${card.tip || ''}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });

    if (state.sort === 'default') {
      list.sort((a, b) => (a.freq ?? a.id ?? 0) - (b.freq ?? b.id ?? 0));
    } else if (state.sort === 'group') {
      list.sort((a, b) => {
        if (groupMeta.isNumeric) {
          return (a.group ?? 0) - (b.group ?? 0) || (a.freq ?? a.id ?? 0) - (b.freq ?? b.id ?? 0);
        }
        return String(a.group ?? '').localeCompare(String(b.group ?? ''), 'pl') || (a.freq ?? a.id ?? 0) - (b.freq ?? b.id ?? 0);
      });
    } else if (state.sort === 'alpha') {
      list.sort((a, b) => String(a.front || '').localeCompare(String(b.front || ''), 'pl'));
    } else if (state.sort === 'random') {
      const orderMap = new Map(state.randomOrder.map((id, idx) => [id, idx]));
      list.sort((a, b) => (orderMap.get(a.id) ?? 0) - (orderMap.get(b.id) ?? 0));
    }

    return list;
  }

  function getFilteredCards(baseCards = null) {
    const base = baseCards || getBaseFilteredCards();
    const now = Date.now();
    if (!state.onlyDue) return base;

    const deckId = state.deck ? state.deck.id : '';
    const summary = getDeckDueSummary(base, state.srsMap, deckId, now);
    const due = summary.dueCards.slice();
    // Keep deferred ("Powtórz") cards at the end of today's session queue in FIFO order
    due.sort((a, b) => {
      const da = state.sessionDeferred.get(a.id) || 0;
      const db = state.sessionDeferred.get(b.id) || 0;
      if (da !== db) return da - db;
      return 0;
    });
    return due;
  }

  function countActiveFilters() {
    let count = 0;
    if (state.search.trim()) count++;
    if (state.category !== 'all') count++;
    if (state.selectedGroup !== null) count++;
    if (state.sort !== 'default') count++;
    return count;
  }

  function renderDrawers() {
    const ttsEnabled = isDeckTtsEnabled();
    el.toggleVoiceBtn.classList.toggle('hidden', !ttsEnabled);
    if (!ttsEnabled) state.voiceOpen = false;

    el.filtersPanel.classList.toggle('hidden', !state.filtersOpen);
    el.toggleFiltersBtn.classList.toggle('is-active', state.filtersOpen);
    el.toggleFiltersBtn.setAttribute('aria-expanded', String(state.filtersOpen));

    el.voicePanel.classList.toggle('hidden', !state.voiceOpen);
    el.toggleVoiceBtn.classList.toggle('is-active', state.voiceOpen);
    el.toggleVoiceBtn.setAttribute('aria-expanded', String(state.voiceOpen));

    const activeCount = countActiveFilters();
    el.activeFiltersBadge.textContent = String(activeCount);
    el.activeFiltersBadge.classList.toggle('hidden', activeCount === 0);
  }

  function renderFiltersContent() {
    const groupMeta = getDeckGroupMeta();

    el.sortOptionGroup.hidden = groupMeta.values.length === 0;
    if (groupMeta.values.length === 0 && state.sort === 'group') {
      state.sort = 'default';
      el.sortSelect.value = 'default';
    }

    const cats = (state.deck && state.deck.categories && typeof state.deck.categories === 'object')
      ? state.deck.categories
      : null;
    const catEntries = cats ? Object.entries(cats) : [];

    if (catEntries.length === 0) {
      el.categoryRow.classList.add('hidden');
    } else {
      el.categoryRow.classList.remove('hidden');
      el.categoryFilters.innerHTML = '';
      [['all', 'Wszystkie'], ...catEntries].forEach(([key, label]) => {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.textContent = label;
        btn.className = state.category === key ? 'chip active-sky' : 'chip';
        btn.addEventListener('click', () => {
          state.category = key;
          state.currentIndex = 0;
          state.isFlipped = false;
          renderStudy();
        });
        el.categoryFilters.appendChild(btn);
      });
    }

    if (groupMeta.values.length === 0) {
      el.groupRow.classList.add('hidden');
    } else {
      el.groupRow.classList.remove('hidden');
      el.groupLabel.textContent = `${state.deck.groupLabel || 'Grupy'}:`;
      const titles = state.deck.groupTitles || {};

      el.groupFilters.innerHTML = '';
      const options = [{ val: null, label: 'Wszystkie' }].concat(
        groupMeta.values.map((g) => ({ val: g, label: formatGroupValue(g) }))
      );

      options.forEach((opt) => {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.textContent = opt.label;
        if (opt.val !== null && titles[String(opt.val)]) btn.title = titles[String(opt.val)];
        btn.className = state.selectedGroup === opt.val ? 'chip active-accent' : 'chip';
        btn.addEventListener('click', () => {
          state.selectedGroup = opt.val;
          state.currentIndex = 0;
          state.isFlipped = false;
          renderStudy();
        });
        el.groupFilters.appendChild(btn);
      });

      if (state.selectedGroup !== null && groupMeta.supportsCumulative) {
        el.groupModeWrapper.classList.remove('hidden');
        el.modeUpto.textContent = state.deck.groupCumulativeLabel || 'Do tej grupy';
        el.modeExact.textContent = state.deck.groupExactLabel || 'Tylko ta grupa';
        el.modeUpto.classList.toggle('active', state.groupMode === 'upto');
        el.modeExact.classList.toggle('active', state.groupMode === 'exact');
        const gTitle = titles[String(state.selectedGroup)] || formatGroupValue(state.selectedGroup);
        const prefix = state.deck.groupPrefix || 'Grupa';
        const firstVal = groupMeta.values[0];
        el.groupSubtitle.textContent = state.groupMode === 'upto'
          ? `Zakres: od ${prefix} ${firstVal} do ${state.selectedGroup} (${gTitle})`
          : `Wybrano: ${gTitle}`;
        el.groupSubtitle.classList.remove('hidden');
      } else if (state.selectedGroup !== null) {
        el.groupModeWrapper.classList.add('hidden');
        const gTitle = titles[String(state.selectedGroup)];
        if (gTitle) {
          el.groupSubtitle.textContent = `Wybrano: ${gTitle}`;
          el.groupSubtitle.classList.remove('hidden');
        } else {
          el.groupSubtitle.classList.add('hidden');
        }
      } else {
        el.groupModeWrapper.classList.add('hidden');
        el.groupSubtitle.classList.add('hidden');
      }
    }
  }

  function renderProgress(baseCards, filteredCards) {
    const now = Date.now();
    const totalBase = baseCards.length;
    const deckId = state.deck ? state.deck.id : '';
    const summary = getDeckDueSummary(baseCards, state.srsMap, deckId, now);
    const dueToday = summary.dueCount;
    const mastered = summary.masteredCount;

    el.dueTodayCount.textContent = String(dueToday);
    el.knownCount.textContent = String(mastered);
    el.totalFilteredCount.textContent = String(totalBase);
    el.listCountBadge.textContent = String(filteredCards.length);
    const pct = totalBase > 0 ? Math.round((mastered / totalBase) * 100) : 0;
    el.progressBar.style.width = `${pct}%`;

    if (summary.effectiveLimit > 0) {
      el.dailyNewSep.classList.remove('hidden');
      el.dailyNewPill.classList.remove('hidden');
      el.dailyNewCount.textContent = `${summary.usedNewToday}/${summary.effectiveLimit}`;
    } else {
      el.dailyNewSep.classList.add('hidden');
      el.dailyNewPill.classList.add('hidden');
    }

    updateNotificationBadges();
  }

  function renderFlashcard(baseCards, filteredCards, autoSpeak = false) {
    if (filteredCards.length === 0) {
      el.emptyState.classList.remove('hidden');
      el.cardStage.classList.add('hidden');

      if (state.onlyDue && baseCards.length > 0) {
        const now = Date.now();
        const deckId = state.deck ? state.deck.id : '';
        const summary = getDeckDueSummary(baseCards, state.srsMap, deckId, now);

        if (summary.limitReached) {
          el.emptyStateIcon.textContent = '🎯';
          el.emptyStateTitle.textContent = 'Dzienny limit osiągnięty!';
          el.emptyStateDesc.textContent = `Poznałeś dziś już ${summary.usedNewToday} z ${summary.effectiveLimit} nowych fiszek i powtórzyłeś wszystkie zaplanowane. Wróć jutro lub dobierz kilka dodatkowych.`;
          el.bonusNewBtn.classList.remove('hidden');
          el.clearFiltersBtn.textContent = 'Przeglądaj wszystkie fiszki';
          return;
        }

        let minDue = Infinity;
        baseCards.forEach((c) => {
          const rec = state.srsMap[String(c.id)];
          if (rec && rec.dueAt > now && rec.dueAt < minDue) minDue = rec.dueAt;
        });
        let nextText = 'Wszystkie fiszki w tym widoku są już zaplanowane na kolejne dni.';
        if (minDue < Infinity) {
          const days = daysUntilDue(minDue, now);
          const when = days <= 1 ? 'jutro' : `za ${days} dni`;
          nextText = `Świetna robota! Najbliższa zaplanowana powtórka: ${when}.`;
        }
        el.emptyStateIcon.textContent = '🎉';
        el.emptyStateTitle.textContent = 'Wszystko powtórzone na dziś!';
        el.emptyStateDesc.textContent = nextText;
        el.bonusNewBtn.classList.add('hidden');
        el.clearFiltersBtn.textContent = 'Przeglądaj wszystkie fiszki';
      } else {
        el.emptyStateIcon.textContent = '🔍';
        el.emptyStateTitle.textContent = 'Brak fiszek dla wybranych filtrów';
        el.emptyStateDesc.textContent = 'Zmień wyszukiwanie lub wyczyść aktywne filtry.';
        el.bonusNewBtn.classList.add('hidden');
        el.clearFiltersBtn.textContent = 'Wyczyść filtry';
      }
      return;
    }

    el.emptyState.classList.add('hidden');
    el.cardStage.classList.remove('hidden');

    if (state.currentIndex >= filteredCards.length) state.currentIndex = 0;
    if (state.currentIndex < 0) state.currentIndex = filteredCards.length - 1;

    const card = filteredCards[state.currentIndex];
    const srsRec = state.srsMap[String(card.id)] || null;
    const status = getCardSrsStatus(srsRec);
    const intervals = previewRatingIntervals(srsRec);
    const cats = state.deck.categories || {};
    const ttsEnabled = isDeckTtsEnabled();

    el.cardCounter.textContent = `Fiszka ${state.currentIndex + 1} z ${filteredCards.length}`;

    if (card.freq !== undefined && card.freq !== null) {
      el.frontRank.textContent = `#${card.freq}`;
      el.frontRank.classList.remove('hidden');
    } else {
      el.frontRank.classList.add('hidden');
    }

    if (card.group !== undefined && card.group !== null && card.group !== '') {
      const grpText = formatGroupValue(card.group);
      el.frontGroup.textContent = grpText;
      el.frontGroup.classList.remove('hidden');
      el.backGroup.textContent = grpText;
      el.backGroup.classList.remove('hidden');
    } else {
      el.frontGroup.classList.add('hidden');
      el.backGroup.classList.add('hidden');
    }

    if (card.category && cats[card.category]) {
      el.frontCategory.textContent = cats[card.category];
      el.frontCategory.classList.remove('hidden');
    } else {
      el.frontCategory.classList.add('hidden');
    }

    el.frontSrsBadge.textContent = status.label;
    el.frontSrsBadge.className = `badge ${status.badgeClass}`;

    if (state.deck.promptText) {
      el.frontPrompt.textContent = state.deck.promptText;
      el.frontPrompt.classList.remove('hidden');
    } else {
      el.frontPrompt.classList.add('hidden');
    }

    el.frontName.textContent = card.front || '';
    el.backNameSmall.textContent = card.front || '';
    el.backLabel.textContent = state.deck.backLabel || 'Odpowiedź';
    el.backPhonetic.textContent = card.back || '';

    if (state.deck.backHint) {
      el.backHint.textContent = state.deck.backHint;
      el.backHint.classList.remove('hidden');
    } else {
      el.backHint.classList.add('hidden');
    }

    if (card.desc) {
      el.backDesc.textContent = card.desc;
      el.backDesc.classList.remove('hidden');
    } else {
      el.backDesc.classList.add('hidden');
    }

    if (card.tip) {
      el.tipTitle.textContent = state.deck.tipLabel || 'Wskazówka';
      el.backTip.textContent = card.tip;
      el.tipBox.classList.remove('hidden');
    } else {
      el.tipBox.classList.add('hidden');
    }

    el.rateAgainInterval.textContent = intervals.again;
    el.rateHardInterval.textContent = intervals.hard;
    el.rateGoodInterval.textContent = intervals.good;

    el.frontTtsActions.classList.toggle('hidden', !ttsEnabled);
    el.backTtsActions.classList.toggle('hidden', !ttsEnabled);

    if (!state.isFlipped && state.revealedCardId !== card.id) {
      state.revealedCardId = null;
    }
    el.flashcard.classList.toggle('is-flipped', state.isFlipped);
    updateRatingButtonsState(card.id);

    if (autoSpeak && ttsEnabled && state.autoplay && state.studyView === 'flashcards') {
      speakText(getCardSpeakText(card), false);
    }
  }

  function updateRatingButtonsState(cardId = null) {
    const canRate = state.isFlipped || (cardId !== null && state.revealedCardId === cardId);
    const disabled = !canRate;
    [el.rateAgainBtn, el.rateHardBtn, el.rateGoodBtn].forEach((btn) => {
      btn.disabled = disabled;
      btn.title = disabled ? 'Odwróć kartę, aby ocenić' : '';
    });
  }

  function renderList(filteredCards) {
    el.listTbody.innerHTML = '';
    if (filteredCards.length === 0) {
      el.listEmpty.classList.remove('hidden');
      return;
    }
    el.listEmpty.classList.add('hidden');

    const groupMeta = getDeckGroupMeta();
    const hasGroups = groupMeta.values.length > 0;
    const ttsEnabled = isDeckTtsEnabled();
    const now = Date.now();
    el.thGroup.classList.toggle('hidden', !hasGroups);
    if (hasGroups) {
      el.thGroup.textContent = state.deck.groupPrefix || 'Grupa';
    }

    filteredCards.forEach((card, idx) => {
      const srsRec = state.srsMap[String(card.id)] || null;
      const status = getCardSrsStatus(srsRec, now);
      const tr = document.createElement('tr');
      const safeId = escapeHtml(card.id);

      const statusStyle = status.isMastered
        ? 'background: var(--emerald-bg); border-color: var(--emerald-border); color: var(--emerald-soft);'
        : (srsRec
          ? 'background: var(--accent-bg); border-color: var(--accent-border); color: var(--accent-soft);'
          : 'background: var(--bg-input); border-color: var(--border); color: var(--muted);');

      tr.innerHTML = `
        <td class="mono tabular" style="font-size: 0.76rem; color: var(--muted);">#${escapeHtml(card.freq ?? (idx + 1))}</td>
        <td>
          <div style="font-weight: 600; color: var(--text);">${escapeHtml(card.front)}</div>
          ${card.desc ? `<div style="font-size: 0.78rem; color: var(--text-secondary); margin-top: 2px;">${escapeHtml(card.desc)}</div>` : ''}
          ${card.tip ? `<div style="font-size: 0.74rem; color: var(--muted); margin-top: 2px;">${escapeHtml(card.tip)}</div>` : ''}
        </td>
        <td style="font-weight: 600; color: var(--accent-soft);">${escapeHtml(card.back)}</td>
        ${hasGroups ? `<td class="col-group"><span class="badge badge-slate">${card.group !== undefined && card.group !== null && card.group !== '' ? escapeHtml(formatGroupValue(card.group)) : '—'}</span></td>` : ''}
        <td style="text-align: right; white-space: nowrap;">
          <div style="display: inline-flex; gap: 5px; align-items: center;">
            ${ttsEnabled ? `
              <button type="button" data-action="speak" data-id="${safeId}" title="Posłuchaj" class="mini-btn" style="background: var(--accent-bg); color: var(--accent-soft);">🔊</button>
              <button type="button" data-action="slow" data-id="${safeId}" title="Wolniej" class="mini-btn" style="background: rgba(51, 65, 85, 0.75); color: var(--text-secondary);">🐢</button>
            ` : ''}
            <button type="button" data-action="toggle-known" data-id="${safeId}" title="${status.isMastered ? 'Przywróć do powtórki dziś' : 'Oznacz jako znane'}" class="mini-btn" style="${statusStyle}">${escapeHtml(status.label)}</button>
            <button type="button" data-action="open-card" data-idx="${idx}" title="Otwórz fiszkę" class="mini-btn" style="background: var(--bg-input); border-color: var(--border); color: var(--text-secondary);">↗</button>
          </div>
        </td>
      `;
      el.listTbody.appendChild(tr);
    });
  }

  function renderStudy(autoSpeak = false) {
    if (!state.deck) return;

    el.studyDeckEmoji.textContent = state.deck.emoji || '🃏';
    el.studyDeckTitle.textContent = state.deck.title || 'Talia';
    el.studyDeckSubtitle.textContent = state.deck.subtitle || pluralPl((state.deck.cards || []).length, 'fiszka', 'fiszki', 'fiszek');

    renderDrawers();
    renderFiltersContent();

    const baseCards = getBaseFilteredCards();
    const filtered = getFilteredCards(baseCards);
    renderProgress(baseCards, filtered);

    const isCards = state.studyView === 'flashcards';
    el.viewFlashcards.classList.toggle('hidden', !isCards);
    el.viewList.classList.toggle('hidden', isCards);
    el.tabFlashcards.classList.toggle('active', isCards);
    el.tabList.classList.toggle('active', !isCards);
    el.tabFlashcards.setAttribute('aria-selected', String(isCards));
    el.tabList.setAttribute('aria-selected', String(!isCards));

    if (isCards) renderFlashcard(baseCards, filtered, autoSpeak);
    else renderList(filtered);
  }

  function rateCurrentCard(rating) {
    if (!state.deck) return;
    const filtered = getFilteredCards();
    const card = filtered[state.currentIndex];
    if (!card) return;
    if (!state.isFlipped && state.revealedCardId !== card.id) return;

    const key = String(card.id);
    const prevRec = state.srsMap[key] || null;
    if (!prevRec) {
      recordNewCardIntroduced(state.deck.id, card.id);
    }
    const nextRec = computeNextSrsRecord(prevRec, rating);
    const days = SRS_INTERVALS_DAYS[nextRec.level];

    state.srsMap[key] = nextRec;
    saveSrsMapForDeck(state.deck.id, state.srsMap);
    updateNotificationBadges();

    if (rating === 'again') {
      state.sessionDeferred.set(card.id, ++state.sessionDeferCounter);
      showToast(`↻ Powtórz: ${card.front} (wróci w tej sesji)`);
      state.isFlipped = false;
      state.revealedCardId = null;
      if (state.onlyDue) {
        renderStudy(true);
      } else {
        goNext();
      }
      return;
    }

    state.sessionDeferred.delete(card.id);
    const intervalLabel = formatIntervalDays(days);
    const labelPrefix = rating === 'hard' ? '⚡ Trudne' : '✓ Znam';
    showToast(`${labelPrefix}: ${card.front} — powtórka za ${intervalLabel}`);

    state.isFlipped = false;
    state.revealedCardId = null;
    if (state.onlyDue) {
      const remaining = getFilteredCards();
      if (state.currentIndex >= remaining.length) state.currentIndex = 0;
      renderStudy(true);
    } else {
      goNext();
    }
  }

  function clearStudyFilters() {
    state.selectedGroup = null;
    state.category = 'all';
    state.search = '';
    state.sort = 'default';
    state.onlyDue = false;
    el.searchInput.value = '';
    el.sortSelect.value = 'default';
    el.onlyUnlearnedToggle.checked = false;
    state.currentIndex = 0;
    state.isFlipped = false;
    renderStudy();
  }

  /* ==================== Event Listeners ==================== */

  el.openCatalogBtn.addEventListener('click', () => openCatalog());
  el.emptyOpenCatalogBtn.addEventListener('click', () => openCatalog());
  el.catalogBackBtn.addEventListener('click', () => setScreen('home'));
  el.studyBackBtn.addEventListener('click', () => setScreen('home'));

  el.catalogRefreshBtn.addEventListener('click', () => fetchCatalog());
  el.catalogRetryBtn.addEventListener('click', () => fetchCatalog());
  el.catalogSearchInput.addEventListener('input', (e) => {
    state.catalogSearch = e.target.value;
    renderCatalog();
  });

  el.tabFlashcards.addEventListener('click', () => { state.studyView = 'flashcards'; renderStudy(); });
  el.tabList.addEventListener('click', () => { state.studyView = 'list'; renderStudy(); });

  el.toggleFiltersBtn.addEventListener('click', () => {
    state.filtersOpen = !state.filtersOpen;
    if (state.filtersOpen) state.voiceOpen = false;
    renderDrawers();
  });

  el.toggleVoiceBtn.addEventListener('click', () => {
    state.voiceOpen = !state.voiceOpen;
    if (state.voiceOpen) state.filtersOpen = false;
    renderDrawers();
  });

  el.voiceSelect.addEventListener('change', (e) => {
    state.selectedVoiceURI = e.target.value;
    const langPrefix = activeLang().toLowerCase().split('-')[0];
    state.voicesByLang[langPrefix] = state.selectedVoiceURI;
    savePrefs();
    speakText('Flipka', false);
  });

  el.rateSlider.addEventListener('input', (e) => {
    state.rate = parseFloat(e.target.value);
    el.rateValue.textContent = `${state.rate.toFixed(2)}x`;
    savePrefs();
  });

  el.autoplayToggle.addEventListener('change', (e) => {
    state.autoplay = e.target.checked;
    savePrefs();
    showToast(state.autoplay ? 'Automatyczne czytanie włączone' : 'Automatyczne czytanie wyłączone');
  });

  el.modeUpto.addEventListener('click', () => {
    state.groupMode = 'upto';
    state.currentIndex = 0;
    state.isFlipped = false;
    renderStudy();
  });

  el.modeExact.addEventListener('click', () => {
    state.groupMode = 'exact';
    state.currentIndex = 0;
    state.isFlipped = false;
    renderStudy();
  });

  el.searchInput.addEventListener('input', (e) => {
    state.search = e.target.value;
    state.currentIndex = 0;
    state.isFlipped = false;
    renderStudy();
  });

  el.sortSelect.addEventListener('change', (e) => {
    state.sort = e.target.value;
    if (state.sort === 'random') shuffleIds();
    state.currentIndex = 0;
    state.isFlipped = false;
    renderStudy();
  });

  el.onlyUnlearnedToggle.addEventListener('change', (e) => {
    state.onlyDue = e.target.checked;
    state.currentIndex = 0;
    state.isFlipped = false;
    renderStudy();
  });

  el.bonusNewBtn.addEventListener('click', () => {
    if (!state.deck) return;
    addDailyBonusQuota(state.deck.id, 5);
    state.currentIndex = 0;
    state.isFlipped = false;
    state.revealedCardId = null;
    showToast('Dodano +5 nowych fiszek na dziś');
    renderStudy(true);
  });

  el.clearFiltersBtn.addEventListener('click', () => {
    const baseCards = getBaseFilteredCards();
    if (state.onlyDue && baseCards.length > 0) {
      state.onlyDue = false;
      el.onlyUnlearnedToggle.checked = false;
      state.currentIndex = 0;
      state.isFlipped = false;
      renderStudy();
    } else {
      clearStudyFilters();
    }
  });

  el.clearFiltersDrawerBtn.addEventListener('click', () => {
    clearStudyFilters();
    showToast('Wyczyszczono filtry');
  });

  /* ==================== Settings Modal ==================== */

  function renderSettingsModal() {
    const limit = state.dailyNewLimit;
    el.dailyLimitInput.value = String(limit);

    el.dailyLimitPresets.querySelectorAll('button[data-limit]').forEach((btn) => {
      const val = parseInt(btn.dataset.limit, 10);
      btn.className = val === limit ? 'chip active-accent' : 'chip';
    });

    el.notifyDotToggle.checked = state.notifyDot;
    el.badgeModeRow.classList.toggle('hidden', !state.notifyDot);
    el.badgeModeDot.classList.toggle('active', state.appBadgeMode === 'dot');
    el.badgeModeCount.classList.toggle('active', state.appBadgeMode === 'count');

    const supportsAppBadge = typeof navigator !== 'undefined' && typeof navigator.setAppBadge === 'function';
    const supportsNotif = typeof window !== 'undefined' && 'Notification' in window;

    if (state.notifyDot && supportsAppBadge && supportsNotif) {
      el.badgePermissionRow.classList.remove('hidden');
      const perm = Notification.permission;
      if (perm === 'granted') {
        el.badgePermissionStatus.textContent = '✓ Uprawnienia systemowe dla ikony PWA są włączone.';
        el.requestBadgePermBtn.classList.add('hidden');
      } else if (perm === 'denied') {
        el.badgePermissionStatus.textContent = 'Powiadomienia są zablokowane w ustawieniach przeglądarki / systemu (na iOS są wymagane dla ikony na ekranie głównym).';
        el.requestBadgePermBtn.classList.add('hidden');
      } else {
        el.badgePermissionStatus.textContent = 'Na iOS (ekran główny) kropka na ikonie wymaga zgody na powiadomienia.';
        el.requestBadgePermBtn.classList.remove('hidden');
      }
    } else {
      el.badgePermissionRow.classList.add('hidden');
    }
  }

  function applySettingsChange() {
    savePrefs();
    renderSettingsModal();
    if (state.screen === 'home') renderHome();
    else if (state.screen === 'study') {
      state.currentIndex = 0;
      state.isFlipped = false;
      state.revealedCardId = null;
      renderStudy();
    } else {
      updateNotificationBadges();
    }
  }

  function setDailyNewLimit(rawVal) {
    const parsed = parseInt(rawVal, 10);
    const next = Number.isFinite(parsed) && parsed >= 0 ? Math.min(999, parsed) : DEFAULT_DAILY_NEW_LIMIT;
    state.dailyNewLimit = next;
    applySettingsChange();
  }

  function openSettingsModal() {
    renderSettingsModal();
    el.settingsModal.classList.remove('hidden');
  }

  function closeSettingsModal() {
    el.settingsModal.classList.add('hidden');
  }

  el.openSettingsBtn.addEventListener('click', openSettingsModal);
  el.studySettingsBtn.addEventListener('click', openSettingsModal);
  el.closeSettingsBtn.addEventListener('click', closeSettingsModal);
  el.closeSettingsXBtn.addEventListener('click', closeSettingsModal);
  el.settingsModal.addEventListener('click', (e) => {
    if (e.target === el.settingsModal) closeSettingsModal();
  });

  el.dailyLimitPresets.addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-limit]');
    if (!btn) return;
    setDailyNewLimit(btn.dataset.limit);
    showToast(state.dailyNewLimit > 0 ? `Limit nowych fiszek: ${state.dailyNewLimit} dziennie` : 'Limit nowych fiszek wyłączony');
  });

  el.dailyLimitInput.addEventListener('change', (e) => {
    setDailyNewLimit(e.target.value);
    showToast(state.dailyNewLimit > 0 ? `Limit nowych fiszek: ${state.dailyNewLimit} dziennie` : 'Limit nowych fiszek wyłączony');
  });

  el.notifyDotToggle.addEventListener('change', (e) => {
    state.notifyDot = e.target.checked;
    applySettingsChange();
    showToast(state.notifyDot ? 'Kropka powiadomień włączona' : 'Kropka powiadomień wyłączona');
  });

  el.badgeModeDot.addEventListener('click', () => {
    state.appBadgeMode = 'dot';
    applySettingsChange();
  });

  el.badgeModeCount.addEventListener('click', () => {
    state.appBadgeMode = 'count';
    applySettingsChange();
  });

  el.requestBadgePermBtn.addEventListener('click', async () => {
    if (typeof window === 'undefined' || !('Notification' in window)) return;
    try {
      const result = await Notification.requestPermission();
      renderSettingsModal();
      updateNotificationBadges();
      showToast(result === 'granted' ? 'Uprawnienia ikony zostały włączone' : 'Nie przyznano uprawnień');
    } catch (_) {
      showToast('Nie udało się poprosić o uprawnienia.');
    }
  });

  // Reset Progress Modal
  el.resetProgressBtn.addEventListener('click', () => el.resetModal.classList.remove('hidden'));
  el.cancelResetBtn.addEventListener('click', () => el.resetModal.classList.add('hidden'));
  el.resetModal.addEventListener('click', (e) => {
    if (e.target === el.resetModal) el.resetModal.classList.add('hidden');
  });
  el.confirmResetBtn.addEventListener('click', () => {
    if (!state.deck) return;
    state.srsMap = {};
    state.sessionDeferred = new Map();
    state.sessionDeferCounter = 0;
    clearSrsForDeck(state.deck.id);
    el.resetModal.classList.add('hidden');
    showToast('Harmonogram powtórek w tej talii został zresetowany');
    renderStudy();
  });

  // Uninstall Deck Modal
  el.cancelUninstallBtn.addEventListener('click', () => {
    state.pendingUninstallId = null;
    el.uninstallModal.classList.add('hidden');
  });
  el.uninstallModal.addEventListener('click', (e) => {
    if (e.target === el.uninstallModal) {
      state.pendingUninstallId = null;
      el.uninstallModal.classList.add('hidden');
    }
  });
  el.confirmUninstallBtn.addEventListener('click', confirmUninstallDeck);

  // Flashcard interactions
  function toggleFlip() {
    state.isFlipped = !state.isFlipped;
    el.flashcard.classList.toggle('is-flipped', state.isFlipped);
    const filtered = getFilteredCards();
    const card = filtered[state.currentIndex];
    if (state.isFlipped && card) {
      state.revealedCardId = card.id;
    }
    updateRatingButtonsState(card ? card.id : null);
  }

  let touchStartX = 0;
  let touchStartY = 0;
  let swipeHandled = false;

  el.flashcard.addEventListener('touchstart', (e) => {
    if (e.touches.length !== 1) return;
    touchStartX = e.touches[0].clientX;
    touchStartY = e.touches[0].clientY;
    swipeHandled = false;
  }, { passive: true });

  el.flashcard.addEventListener('touchend', (e) => {
    if (e.changedTouches.length !== 1) return;
    const dx = e.changedTouches[0].clientX - touchStartX;
    const dy = e.changedTouches[0].clientY - touchStartY;
    if (Math.abs(dx) > 55 && Math.abs(dx) > Math.abs(dy) * 1.4) {
      swipeHandled = true;
      if (dx < 0) goNext();
      else goPrev();
    }
  }, { passive: true });

  el.flashcard.addEventListener('click', (e) => {
    if (swipeHandled) {
      swipeHandled = false;
      return;
    }
    if (!e.target.closest('button')) toggleFlip();
  });

  el.flashcard.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      e.stopPropagation();
      toggleFlip();
    }
  });

  el.flipBtn.addEventListener('click', toggleFlip);

  function speakCurrent(slow, btn) {
    if (!isDeckTtsEnabled()) return;
    const filtered = getFilteredCards();
    const card = filtered[state.currentIndex];
    if (card) speakText(getCardSpeakText(card), slow, btn);
  }

  el.frontSpeakBtn.addEventListener('click', (e) => { e.stopPropagation(); speakCurrent(false, el.frontSpeakBtn); });
  el.frontSlowBtn.addEventListener('click', (e) => { e.stopPropagation(); speakCurrent(true, el.frontSlowBtn); });
  el.backSpeakBtn.addEventListener('click', (e) => { e.stopPropagation(); speakCurrent(false, el.backSpeakBtn); });
  el.backSlowBtn.addEventListener('click', (e) => { e.stopPropagation(); speakCurrent(true, el.backSlowBtn); });

  function goNext() {
    const filtered = getFilteredCards();
    if (filtered.length === 0) return;
    state.currentIndex = (state.currentIndex + 1) % filtered.length;
    state.isFlipped = false;
    state.revealedCardId = null;
    renderStudy(true);
  }

  function goPrev() {
    const filtered = getFilteredCards();
    if (filtered.length === 0) return;
    state.currentIndex = (state.currentIndex - 1 + filtered.length) % filtered.length;
    state.isFlipped = false;
    state.revealedCardId = null;
    renderStudy(true);
  }

  el.nextBtn.addEventListener('click', goNext);
  el.prevBtn.addEventListener('click', goPrev);

  el.rateAgainBtn.addEventListener('click', () => rateCurrentCard('again'));
  el.rateHardBtn.addEventListener('click', () => rateCurrentCard('hard'));
  el.rateGoodBtn.addEventListener('click', () => rateCurrentCard('good'));

  // List actions
  el.listTbody.addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-action]');
    if (!btn || !state.deck) return;
    const action = btn.dataset.action;

    if (action === 'open-card') {
      state.currentIndex = parseInt(btn.dataset.idx, 10) || 0;
      state.isFlipped = false;
      state.revealedCardId = null;
      state.studyView = 'flashcards';
      renderStudy(true);
      return;
    }

    const rawId = btn.dataset.id;
    const card = (state.deck.cards || []).find((c) => String(c.id) === rawId);
    if (!card) return;

    if (action === 'speak') speakText(getCardSpeakText(card), false, btn);
    else if (action === 'slow') speakText(getCardSpeakText(card), true, btn);
    else if (action === 'toggle-known') {
      const key = String(card.id);
      const existing = state.srsMap[key] || null;
      const status = getCardSrsStatus(existing);
      if (status.isMastered) {
        state.srsMap[key] = computeNextSrsRecord(existing, 'again');
      } else {
        if (!existing) recordNewCardIntroduced(state.deck.id, card.id);
        state.srsMap[key] = computeNextSrsRecord(existing, 'good');
      }
      saveSrsMapForDeck(state.deck.id, state.srsMap);
      renderStudy();
    }
  });

  // Keyboard shortcuts
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      if (!el.settingsModal.classList.contains('hidden')) {
        closeSettingsModal();
        return;
      }
      if (!el.resetModal.classList.contains('hidden')) {
        el.resetModal.classList.add('hidden');
        return;
      }
      if (!el.uninstallModal.classList.contains('hidden')) {
        state.pendingUninstallId = null;
        el.uninstallModal.classList.add('hidden');
        return;
      }
    }

    if (e.target.tagName === 'INPUT' || e.target.tagName === 'SELECT' || e.target.tagName === 'TEXTAREA') return;
    if (!el.settingsModal.classList.contains('hidden') || !el.resetModal.classList.contains('hidden') || !el.uninstallModal.classList.contains('hidden')) return;
    if (state.screen !== 'study' || state.studyView !== 'flashcards') return;

    if (e.key === 'ArrowRight') { e.preventDefault(); goNext(); }
    else if (e.key === 'ArrowLeft') { e.preventDefault(); goPrev(); }
    else if (e.key === ' ') { e.preventDefault(); toggleFlip(); }
    else if (e.key === '1') { e.preventDefault(); rateCurrentCard('again'); }
    else if (e.key === '2') { e.preventDefault(); rateCurrentCard('hard'); }
    else if (e.key === '3') { e.preventDefault(); rateCurrentCard('good'); }
    else if (e.key.toLowerCase() === 's') { e.preventDefault(); speakCurrent(false, state.isFlipped ? el.backSpeakBtn : el.frontSpeakBtn); }
    else if (e.key.toLowerCase() === 'w') { e.preventDefault(); speakCurrent(true, state.isFlipped ? el.backSlowBtn : el.frontSlowBtn); }
  });

  /* ==================== Init ==================== */

  async function init() {
    loadPrefs();
    await reloadInstalledDecks();
    updateNotificationBadges();

    const params = new URLSearchParams(window.location.search);
    const viewParam = params.get('view');
    const modeParam = params.get('mode');

    if (viewParam === 'catalog') {
      openCatalog();
      autoUpdateInstalledDecks({ force: true });
      return;
    }

    if ((modeParam === 'review' || modeParam === 'random') && state.installedDecks.length > 0) {
      let lastId = '';
      try { lastId = localStorage.getItem(LAST_DECK_KEY) || ''; } catch (_) {}
      const target = getInstalledRecord(lastId) || state.installedDecks[0];
      openDeck(target.id);
      if (modeParam === 'review') {
        state.onlyDue = true;
        el.onlyUnlearnedToggle.checked = true;
      } else if (modeParam === 'random') {
        state.sort = 'random';
        el.sortSelect.value = 'random';
        shuffleIds();
      }
      renderStudy();
      autoUpdateInstalledDecks({ force: true });
      return;
    }

    applyHashRoute();
    autoUpdateInstalledDecks({ force: true });
  }

  window.addEventListener('online', () => {
    autoUpdateInstalledDecks({ force: true });
  });

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') {
      const todayKey = getLocalDateKey();
      if (todayKey !== state.lastActiveDateKey) {
        state.lastActiveDateKey = todayKey;
        if (state.screen === 'home') renderHome();
        else if (state.screen === 'study') renderStudy();
        else updateNotificationBadges();
      } else {
        updateNotificationBadges();
      }
      autoUpdateInstalledDecks({ force: false });
    }
  });

  init();
})();
