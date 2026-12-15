package pl.pankrzysztofb.flipka.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

@Serializable
data class CatalogIndex(
    val version: Int = 1,
    val decks: List<CatalogDeckMeta> = emptyList()
)

@Serializable
data class CatalogDeckMeta(
    val id: String,
    val title: String = "",
    val subtitle: String? = null,
    val emoji: String? = null,
    val lang: String? = null,
    val cardCount: Int? = null,
    val file: String = "",
    val tags: List<String> = emptyList()
)

@Serializable
data class Deck(
    val id: String = "",
    val title: String = "",
    val subtitle: String? = null,
    val emoji: String? = null,
    val lang: String? = null,
    val tts: Boolean = true,
    val ttsSide: String = "front",
    val promptText: String? = null,
    val backLabel: String? = null,
    val backHint: String? = null,
    val tipLabel: String? = null,
    val groupLabel: String? = null,
    val groupPrefix: String? = null,
    val groupCumulative: Boolean? = null,
    val groupCumulativeLabel: String? = null,
    val groupExactLabel: String? = null,
    val groupTitles: Map<String, String> = emptyMap(),
    val categories: Map<String, String> = emptyMap(),
    val cards: List<Card> = emptyList()
)

@Serializable
data class Card(
    val id: JsonPrimitive,
    val front: String = "",
    val back: String = "",
    val freq: Int? = null,
    val tts: String? = null,
    val group: JsonPrimitive? = null,
    val category: String? = null,
    val desc: String? = null,
    val tip: String? = null
) {
    val idKey: String
        get() = id.content

    val idNumericOrNull: Int?
        get() = id.intOrNull

    val groupKey: String?
        get() = group?.content?.takeIf { it.isNotBlank() }

    val groupIntOrNull: Int?
        get() = group?.intOrNull
}

@Serializable
data class InstalledDeckRecord(
    val id: String,
    val file: String,
    val installedAt: Long,
    val updatedAt: Long,
    val deck: Deck
)

@Serializable
data class SrsRecord(
    val level: Int = 0,
    val dueAt: Long = 0L,
    val lastReviewedAt: Long = 0L,
    val reps: Int = 0,
    val lapses: Int = 0
)

@Serializable
data class DailyRecord(
    val date: String,
    val introducedIds: List<String> = emptyList(),
    val extraQuota: Int = 0
)

@Serializable
data class AppPreferences(
    val rate: Float = 0.9f,
    val autoplay: Boolean = false,
    val voicesByLang: Map<String, String> = emptyMap(),
    val dailyNewLimit: Int = 10, // 0 = unlimited
    val notificationsEnabled: Boolean = true,
    val stickyNotification: Boolean = true,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val catalogBaseUrl: String = DEFAULT_CATALOG_BASE_URL,
    val lastDeckId: String = ""
) {
    companion object {
        const val DEFAULT_CATALOG_BASE_URL = "https://pankrzysztofb.github.io/flipka/"
    }
}

@Serializable
data class ProgressBackup(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val srsByDeck: Map<String, Map<String, SrsRecord>> = emptyMap(),
    val dailyByDeck: Map<String, DailyRecord> = emptyMap(),
    val preferences: AppPreferences? = null
)
