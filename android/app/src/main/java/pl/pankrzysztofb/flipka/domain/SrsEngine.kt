package pl.pankrzysztofb.flipka.domain

import pl.pankrzysztofb.flipka.data.model.Card
import pl.pankrzysztofb.flipka.data.model.DailyRecord
import pl.pankrzysztofb.flipka.data.model.Deck
import pl.pankrzysztofb.flipka.data.model.SrsRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class Rating {
    AGAIN,
    HARD,
    GOOD
}

enum class SrsBadgeKind {
    NEW,
    DUE,
    MASTERED
}

data class CardSrsStatus(
    val label: String,
    val shortLabel: String,
    val kind: SrsBadgeKind,
    val isDue: Boolean,
    val isMastered: Boolean
)

data class RatingIntervalPreview(
    val again: String,
    val hard: String,
    val good: String
)

data class DeckDueSummary(
    val dueReviews: List<Card>,
    val unseenCards: List<Card>,
    val newAllowed: List<Card>,
    val dueCards: List<Card>,
    val masteredCount: Int,
    val usedNewToday: Int,
    val effectiveLimit: Int,
    val remainingNewQuota: Int,
    val limitReached: Boolean
) {
    val dueCount: Int get() = dueCards.size
    val dueReviewsCount: Int get() = dueReviews.size
    val newAllowedCount: Int get() = newAllowed.size
    val unseenTotal: Int get() = unseenCards.size
}

data class DeckGroupMeta(
    val values: List<String>,
    val isNumeric: Boolean,
    val supportsCumulative: Boolean
)

object SrsEngine {
    val INTERVALS_DAYS = intArrayOf(0, 1, 3, 7, 14, 30)

    fun localDateKey(nowMillis: Long = System.currentTimeMillis(), zoneId: ZoneId = ZoneId.systemDefault()): String {
        val date = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return date.toString() // YYYY-MM-DD
    }

    fun startOfLocalDay(tsMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        val date = Instant.ofEpochMilli(tsMillis).atZone(zoneId).toLocalDate()
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun dueTimestampForDays(
        days: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        if (days <= 0) return nowMillis
        val date = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().plusDays(days.toLong())
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun daysUntilDue(
        dueAt: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val dueDate = Instant.ofEpochMilli(dueAt).atZone(zoneId).toLocalDate()
        return ChronoUnit.DAYS.between(today, dueDate).toInt()
    }

    fun formatIntervalDays(days: Int): String = when {
        days <= 0 -> "Dziś"
        days == 1 -> "1 dzień"
        else -> "$days dni"
    }

    fun getNextLevelForRating(srsRec: SrsRecord?, rating: Rating): Int {
        val maxLevel = INTERVALS_DAYS.lastIndex
        val currentLevel = srsRec?.level ?: 0
        return when (rating) {
            Rating.AGAIN -> 0
            Rating.HARD -> when {
                currentLevel == 0 -> 1
                currentLevel >= maxLevel -> maxLevel - 1
                else -> currentLevel
            }
            Rating.GOOD -> when {
                currentLevel == 0 -> 2
                else -> (currentLevel + 1).coerceAtMost(maxLevel)
            }
        }
    }

    fun previewRatingIntervals(srsRec: SrsRecord?): RatingIntervalPreview = RatingIntervalPreview(
        again = formatIntervalDays(INTERVALS_DAYS[getNextLevelForRating(srsRec, Rating.AGAIN)]),
        hard = formatIntervalDays(INTERVALS_DAYS[getNextLevelForRating(srsRec, Rating.HARD)]),
        good = formatIntervalDays(INTERVALS_DAYS[getNextLevelForRating(srsRec, Rating.GOOD)])
    )

    fun computeNextSrsRecord(
        srsRec: SrsRecord?,
        rating: Rating,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SrsRecord {
        val nextLevel = getNextLevelForRating(srsRec, rating)
        val days = INTERVALS_DAYS[nextLevel]
        return SrsRecord(
            level = nextLevel,
            dueAt = dueTimestampForDays(days, nowMillis, zoneId),
            lastReviewedAt = nowMillis,
            reps = (srsRec?.reps ?: 0) + 1,
            lapses = (srsRec?.lapses ?: 0) + if (rating == Rating.AGAIN) 1 else 0
        )
    }

    fun getCardSrsStatus(
        srsRec: SrsRecord?,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): CardSrsStatus {
        if (srsRec == null) {
            return CardSrsStatus(
                label = "Nowa",
                shortLabel = "Nowa",
                kind = SrsBadgeKind.NEW,
                isDue = true,
                isMastered = false
            )
        }
        if (srsRec.dueAt <= nowMillis) {
            val label = if (srsRec.lapses > 0 && srsRec.level == 0) "Powtórz dziś" else "Do powtórki"
            return CardSrsStatus(
                label = label,
                shortLabel = "Dziś",
                kind = SrsBadgeKind.DUE,
                isDue = true,
                isMastered = false
            )
        }
        val days = daysUntilDue(srsRec.dueAt, nowMillis, zoneId)
        val whenText = if (days <= 1) "Jutro" else "Za $days dni"
        return CardSrsStatus(
            label = "✓ $whenText",
            shortLabel = whenText,
            kind = SrsBadgeKind.MASTERED,
            isDue = false,
            isMastered = true
        )
    }

    fun getDeckDueSummary(
        cards: List<Card>,
        srsMap: Map<String, SrsRecord>,
        dailyNewLimit: Int,
        dailyRecord: DailyRecord?,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DeckDueSummary {
        val dueReviews = ArrayList<Card>()
        val unseenCards = ArrayList<Card>()
        var masteredCount = 0

        for (card in cards) {
            val rec = srsMap[card.idKey]
            when {
                rec == null -> unseenCards.add(card)
                rec.dueAt <= nowMillis -> dueReviews.add(card)
                else -> masteredCount++
            }
        }

        val todayKey = localDateKey(nowMillis, zoneId)
        val activeDaily = if (dailyRecord != null && dailyRecord.date == todayKey) {
            dailyRecord
        } else {
            DailyRecord(date = todayKey)
        }

        val baseLimit = dailyNewLimit.coerceAtLeast(0)
        val usedNewToday = activeDaily.introducedIds.size
        val effectiveLimit = if (baseLimit > 0) baseLimit + activeDaily.extraQuota.coerceAtLeast(0) else 0
        val remainingNewQuota = if (effectiveLimit > 0) {
            (effectiveLimit - usedNewToday).coerceAtLeast(0)
        } else {
            unseenCards.size
        }
        val newAllowed = if (effectiveLimit > 0) {
            unseenCards.take(remainingNewQuota)
        } else {
            unseenCards
        }
        val dueCards = dueReviews + newAllowed
        val limitReached = effectiveLimit > 0 && remainingNewQuota == 0 && unseenCards.isNotEmpty()

        return DeckDueSummary(
            dueReviews = dueReviews,
            unseenCards = unseenCards,
            newAllowed = newAllowed,
            dueCards = dueCards,
            masteredCount = masteredCount,
            usedNewToday = usedNewToday,
            effectiveLimit = effectiveLimit,
            remainingNewQuota = remainingNewQuota,
            limitReached = limitReached
        )
    }

    fun getDeckGroupMeta(deck: Deck?): DeckGroupMeta {
        if (deck == null || deck.cards.isEmpty()) {
            return DeckGroupMeta(emptyList(), isNumeric = false, supportsCumulative = false)
        }
        val seen = LinkedHashSet<String>()
        var allNumbers = true
        for (card in deck.cards) {
            val key = card.groupKey ?: continue
            if (card.groupIntOrNull == null) allNumbers = false
            seen.add(key)
        }
        if (seen.isEmpty()) {
            return DeckGroupMeta(emptyList(), isNumeric = false, supportsCumulative = false)
        }
        val values = if (allNumbers) {
            seen.sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE }
        } else {
            seen.toList()
        }
        val supportsCumulative = allNumbers && (
            deck.groupCumulative == true || !deck.groupCumulativeLabel.isNullOrBlank()
        )
        return DeckGroupMeta(values, allNumbers, supportsCumulative)
    }

    fun formatGroupValue(deck: Deck?, groupKey: String): String {
        val intVal = groupKey.toIntOrNull()
        if (intVal != null) {
            val prefix = deck?.groupPrefix?.takeIf { it.isNotBlank() } ?: "Grupa"
            return "$prefix $intVal"
        }
        return deck?.groupTitles?.get(groupKey) ?: groupKey
    }

    fun getCardSpeakText(deck: Deck?, card: Card): String {
        if (!card.tts.isNullOrBlank()) return card.tts
        if (deck?.ttsSide == "back") return card.back.ifBlank { card.front }
        return card.front
    }

    fun pluralPl(n: Int, one: String, few: String, many: String): String {
        val abs = kotlin.math.abs(n)
        val mod10 = abs % 10
        val mod100 = abs % 100
        return when {
            abs == 1 -> "$n $one"
            mod10 in 2..4 && mod100 !in 12..14 -> "$n $few"
            else -> "$n $many"
        }
    }

    fun nextMidnightMillis(nowMillis: Long = System.currentTimeMillis(), zoneId: ZoneId = ZoneId.systemDefault()): Long {
        val tomorrow: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().plusDays(1)
        return tomorrow.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }
}
