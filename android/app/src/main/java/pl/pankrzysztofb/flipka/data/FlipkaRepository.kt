package pl.pankrzysztofb.flipka.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pl.pankrzysztofb.flipka.data.model.AppPreferences
import pl.pankrzysztofb.flipka.data.model.CatalogDeckMeta
import pl.pankrzysztofb.flipka.data.model.CatalogIndex
import pl.pankrzysztofb.flipka.data.model.DailyRecord
import pl.pankrzysztofb.flipka.data.model.Deck
import pl.pankrzysztofb.flipka.data.model.InstalledDeckRecord
import pl.pankrzysztofb.flipka.data.model.ProgressBackup
import pl.pankrzysztofb.flipka.data.model.SrsRecord
import pl.pankrzysztofb.flipka.domain.DeckDueSummary
import pl.pankrzysztofb.flipka.domain.Rating
import pl.pankrzysztofb.flipka.domain.SrsEngine
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class DeckDueItem(
    val deckId: String,
    val title: String,
    val emoji: String,
    val dueCount: Int,
    val summary: DeckDueSummary
)

data class DueNotificationSummary(
    val totalDue: Int,
    val deckItems: List<DeckDueItem>
)

class FlipkaRepository(context: Context) {

    private val appContext = context.applicationContext
    private val storeDir = File(appContext.filesDir, "flipka_store").apply { mkdirs() }
    private val decksDir = File(storeDir, "decks").apply { mkdirs() }
    private val srsDir = File(storeDir, "srs").apply { mkdirs() }
    private val dailyDir = File(storeDir, "daily").apply { mkdirs() }
    private val prefsFile = File(storeDir, "preferences.json")

    private val ioMutex = Mutex()

    private var lastAutoSyncAt: Long = 0L

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private fun safeFileName(id: String): String =
        id.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".json"

    private fun writeTextAtomic(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    suspend fun getPreferences(): AppPreferences = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            readPreferencesLocked()
        }
    }

    private fun readPreferencesLocked(): AppPreferences {
        if (!prefsFile.exists()) return AppPreferences()
        return runCatching {
            json.decodeFromString<AppPreferences>(prefsFile.readText(Charsets.UTF_8))
        }.getOrDefault(AppPreferences())
    }

    suspend fun savePreferences(prefs: AppPreferences) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            writeTextAtomic(prefsFile, json.encodeToString(prefs))
        }
    }

    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences): AppPreferences =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                val updated = transform(readPreferencesLocked())
                writeTextAtomic(prefsFile, json.encodeToString(updated))
                updated
            }
        }

    suspend fun getInstalledDecks(): List<InstalledDeckRecord> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            readInstalledDecksLocked()
        }
    }

    private fun readInstalledDecksLocked(): List<InstalledDeckRecord> {
        val files = decksDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                json.decodeFromString<InstalledDeckRecord>(file.readText(Charsets.UTF_8))
            }.getOrNull()
        }.sortedBy { it.installedAt }
    }

    suspend fun getInstalledDeck(deckId: String): InstalledDeckRecord? = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val file = File(decksDir, safeFileName(deckId))
            if (!file.exists()) return@withLock null
            runCatching {
                json.decodeFromString<InstalledDeckRecord>(file.readText(Charsets.UTF_8))
            }.getOrNull()
        }
    }

    suspend fun getSrsMap(deckId: String): Map<String, SrsRecord> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            readSrsMapLocked(deckId)
        }
    }

    private fun readSrsMapLocked(deckId: String): Map<String, SrsRecord> {
        val file = File(srsDir, safeFileName(deckId))
        if (!file.exists()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, SrsRecord>>(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyMap())
    }

    suspend fun saveSrsMap(deckId: String, map: Map<String, SrsRecord>) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            writeTextAtomic(File(srsDir, safeFileName(deckId)), json.encodeToString(map))
        }
    }

    suspend fun getDailyRecord(
        deckId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): DailyRecord = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            readDailyRecordLocked(deckId, SrsEngine.localDateKey(nowMillis))
        }
    }

    private fun readDailyRecordLocked(deckId: String, todayKey: String): DailyRecord {
        val file = File(dailyDir, safeFileName(deckId))
        if (!file.exists()) return DailyRecord(date = todayKey)
        val parsed = runCatching {
            json.decodeFromString<DailyRecord>(file.readText(Charsets.UTF_8))
        }.getOrNull()
        return if (parsed != null && parsed.date == todayKey) parsed else DailyRecord(date = todayKey)
    }

    private fun writeDailyRecordLocked(deckId: String, record: DailyRecord) {
        writeTextAtomic(File(dailyDir, safeFileName(deckId)), json.encodeToString(record))
    }

    suspend fun rateCard(
        deckId: String,
        cardId: String,
        rating: Rating,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Map<String, SrsRecord>, DailyRecord> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val srsMap = readSrsMapLocked(deckId).toMutableMap()
            val prev = srsMap[cardId]
            val todayKey = SrsEngine.localDateKey(nowMillis)
            var daily = readDailyRecordLocked(deckId, todayKey)

            if (prev == null && cardId !in daily.introducedIds) {
                daily = daily.copy(introducedIds = daily.introducedIds + cardId)
                writeDailyRecordLocked(deckId, daily)
            }

            val next = SrsEngine.computeNextSrsRecord(prev, rating, nowMillis)
            srsMap[cardId] = next
            writeTextAtomic(File(srsDir, safeFileName(deckId)), json.encodeToString(srsMap))
            srsMap to daily
        }
    }

    suspend fun toggleCardKnown(
        deckId: String,
        cardId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Map<String, SrsRecord>, DailyRecord> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val srsMap = readSrsMapLocked(deckId).toMutableMap()
            val prev = srsMap[cardId]
            val status = SrsEngine.getCardSrsStatus(prev, nowMillis)
            val todayKey = SrsEngine.localDateKey(nowMillis)
            var daily = readDailyRecordLocked(deckId, todayKey)

            if (status.isMastered) {
                srsMap[cardId] = SrsEngine.computeNextSrsRecord(prev, Rating.AGAIN, nowMillis)
            } else {
                if (prev == null && cardId !in daily.introducedIds) {
                    daily = daily.copy(introducedIds = daily.introducedIds + cardId)
                    writeDailyRecordLocked(deckId, daily)
                }
                srsMap[cardId] = SrsEngine.computeNextSrsRecord(prev, Rating.GOOD, nowMillis)
            }
            writeTextAtomic(File(srsDir, safeFileName(deckId)), json.encodeToString(srsMap))
            srsMap to daily
        }
    }

    suspend fun addDailyBonusQuota(
        deckId: String,
        delta: Int = 5,
        nowMillis: Long = System.currentTimeMillis()
    ): DailyRecord = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val todayKey = SrsEngine.localDateKey(nowMillis)
            val cur = readDailyRecordLocked(deckId, todayKey)
            val updated = cur.copy(extraQuota = cur.extraQuota + delta.coerceAtLeast(0))
            writeDailyRecordLocked(deckId, updated)
            updated
        }
    }

    suspend fun clearProgressForDeck(deckId: String) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            File(srsDir, safeFileName(deckId)).delete()
            File(dailyDir, safeFileName(deckId)).delete()
        }
    }

    suspend fun uninstallDeck(deckId: String, clearProgress: Boolean) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            File(decksDir, safeFileName(deckId)).delete()
            if (clearProgress) {
                File(srsDir, safeFileName(deckId)).delete()
                File(dailyDir, safeFileName(deckId)).delete()
            }
        }
    }

    suspend fun computeDueNotificationSummary(
        nowMillis: Long = System.currentTimeMillis()
    ): DueNotificationSummary = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val prefs = readPreferencesLocked()
            val decks = readInstalledDecksLocked()
            val todayKey = SrsEngine.localDateKey(nowMillis)
            val items = mutableListOf<DeckDueItem>()
            var totalDue = 0

            for (rec in decks) {
                val deck = rec.deck
                val srsMap = readSrsMapLocked(deck.id)
                val daily = readDailyRecordLocked(deck.id, todayKey)
                val summary = SrsEngine.getDeckDueSummary(
                    cards = deck.cards,
                    srsMap = srsMap,
                    dailyNewLimit = prefs.dailyNewLimit,
                    dailyRecord = daily,
                    nowMillis = nowMillis
                )
                totalDue += summary.dueCount
                items += DeckDueItem(
                    deckId = deck.id,
                    title = deck.title.ifBlank { deck.id },
                    emoji = deck.emoji ?: "🃏",
                    dueCount = summary.dueCount,
                    summary = summary
                )
            }
            DueNotificationSummary(totalDue = totalDue, deckItems = items)
        }
    }

    fun resolveRemoteUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val trimmed = relativeOrAbsolute.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        val normalizedBase = baseUrl.trim().let {
            if (it.endsWith("/")) it else "$it/"
        }
        return URI(normalizedBase).resolve(trimmed).toString()
    }

    private fun httpGetText(urlStr: String): String {
        val sep = if ('?' in urlStr) "&" else "?"
        val finalUrl = URL("$urlStr${sep}t=${System.currentTimeMillis()}")
        val conn = (finalUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Flipka-Android/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchCatalog(): List<CatalogDeckMeta> = withContext(Dispatchers.IO) {
        val prefs = getPreferences()
        val url = resolveRemoteUrl(prefs.catalogBaseUrl, "./decks/index.json")
        val body = httpGetText(url)
        val parsed = json.decodeFromString<CatalogIndex>(body)
        parsed.decks
    }

    suspend fun downloadAndInstallDeck(meta: CatalogDeckMeta): InstalledDeckRecord =
        withContext(Dispatchers.IO) {
            val prefs = getPreferences()
            val url = resolveRemoteUrl(prefs.catalogBaseUrl, meta.file)
            val body = httpGetText(url)
            val rawDeck = json.decodeFromString<Deck>(body)
            val deck = rawDeck.copy(
                id = rawDeck.id.ifBlank { meta.id },
                title = rawDeck.title.ifBlank { meta.title.ifBlank { meta.id } }
            )
            require(deck.id.isNotBlank()) { "Talia nie ma identyfikatora" }

            ioMutex.withLock {
                val targetFile = File(decksDir, safeFileName(deck.id))
                val existing = if (targetFile.exists()) {
                    runCatching {
                        json.decodeFromString<InstalledDeckRecord>(targetFile.readText(Charsets.UTF_8))
                    }.getOrNull()
                } else null

                val now = System.currentTimeMillis()
                val record = InstalledDeckRecord(
                    id = deck.id,
                    file = meta.file,
                    installedAt = existing?.installedAt ?: now,
                    updatedAt = now,
                    deck = deck
                )
                writeTextAtomic(targetFile, json.encodeToString(record))
                record
            }
        }

    suspend fun autoUpdateInstalledDecks(force: Boolean = false): List<Deck> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            if (!force && now - lastAutoSyncAt < AUTO_SYNC_COOLDOWN_MS) {
                return@withContext emptyList()
            }
            lastAutoSyncAt = now

            val prefs = getPreferences()
            val snapshot = getInstalledDecks()
            if (snapshot.isEmpty()) return@withContext emptyList()

            val updatedDecks = mutableListOf<Deck>()
            for (rec in snapshot) {
                if (rec.file.isBlank()) continue
                runCatching {
                    val url = resolveRemoteUrl(prefs.catalogBaseUrl, rec.file)
                    val body = httpGetText(url)
                    val rawDeck = json.decodeFromString<Deck>(body)
                    val deck = rawDeck.copy(
                        id = rawDeck.id.ifBlank { rec.id },
                        title = rawDeck.title.ifBlank { rec.deck.title.ifBlank { rec.id } }
                    )
                    if (deck != rec.deck) {
                        ioMutex.withLock {
                            val file = File(decksDir, safeFileName(rec.id))
                            if (file.exists()) {
                                val latest = runCatching {
                                    json.decodeFromString<InstalledDeckRecord>(file.readText(Charsets.UTF_8))
                                }.getOrNull()
                                if (latest != null) {
                                    val updatedRecord = latest.copy(
                                        updatedAt = System.currentTimeMillis(),
                                        deck = deck
                                    )
                                    writeTextAtomic(file, json.encodeToString(updatedRecord))
                                    updatedDecks += deck
                                }
                            }
                        }
                    }
                }
            }
            updatedDecks
        }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val srsByDeck = mutableMapOf<String, Map<String, SrsRecord>>()
            srsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.forEach { f ->
                val id = f.name.removeSuffix(".json")
                runCatching {
                    srsByDeck[id] = json.decodeFromString(f.readText(Charsets.UTF_8))
                }
            }
            val dailyByDeck = mutableMapOf<String, DailyRecord>()
            dailyDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.forEach { f ->
                val id = f.name.removeSuffix(".json")
                runCatching {
                    dailyByDeck[id] = json.decodeFromString(f.readText(Charsets.UTF_8))
                }
            }
            val backup = ProgressBackup(
                version = 1,
                exportedAt = System.currentTimeMillis(),
                srsByDeck = srsByDeck,
                dailyByDeck = dailyByDeck,
                preferences = readPreferencesLocked()
            )
            json.encodeToString(backup)
        }
    }

    suspend fun importBackupJson(rawJson: String): Int = withContext(Dispatchers.IO) {
        val backup = json.decodeFromString<ProgressBackup>(rawJson)
        ioMutex.withLock {
            var decksRestored = 0
            backup.srsByDeck.forEach { (deckId, map) ->
                writeTextAtomic(File(srsDir, safeFileName(deckId)), json.encodeToString(map))
                decksRestored++
            }
            backup.dailyByDeck.forEach { (deckId, rec) ->
                writeDailyRecordLocked(deckId, rec)
            }
            backup.preferences?.let { prefs ->
                writeTextAtomic(prefsFile, json.encodeToString(prefs))
            }
            decksRestored
        }
    }

    companion object {
        private const val AUTO_SYNC_COOLDOWN_MS = 5 * 60 * 1000L
    }
}
