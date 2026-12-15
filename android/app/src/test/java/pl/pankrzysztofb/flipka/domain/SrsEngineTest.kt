package pl.pankrzysztofb.flipka.domain

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.pankrzysztofb.flipka.data.model.Card
import pl.pankrzysztofb.flipka.data.model.DailyRecord
import pl.pankrzysztofb.flipka.data.model.SrsRecord
import java.time.ZoneId

class SrsEngineTest {

    private val zone = ZoneId.of("Europe/Warsaw")

    @Test
    fun ratingTransitionsMatchFlipkaSpec() {
        val now = 1_760_000_000_000L

        // New card -> GOOD jumps to level 2 (3 days)
        val afterGood = SrsEngine.computeNextSrsRecord(null, Rating.GOOD, now, zone)
        assertEquals(2, afterGood.level)
        assertEquals(1, afterGood.reps)
        assertEquals(0, afterGood.lapses)
        assertEquals(3, SrsEngine.daysUntilDue(afterGood.dueAt, now, zone))

        // New card -> HARD goes to level 1 (1 day)
        val afterHard = SrsEngine.computeNextSrsRecord(null, Rating.HARD, now, zone)
        assertEquals(1, afterHard.level)
        assertEquals(1, SrsEngine.daysUntilDue(afterHard.dueAt, now, zone))

        // Level 2 -> AGAIN resets to level 0, increments lapses, due today
        val afterAgain = SrsEngine.computeNextSrsRecord(afterGood, Rating.AGAIN, now, zone)
        assertEquals(0, afterAgain.level)
        assertEquals(1, afterAgain.lapses)
        assertEquals(2, afterAgain.reps)
        assertEquals(now, afterAgain.dueAt)

        // Max level -> HARD steps down by 1
        val maxRec = SrsRecord(level = 5, dueAt = now, lastReviewedAt = now, reps = 6, lapses = 0)
        assertEquals(4, SrsEngine.getNextLevelForRating(maxRec, Rating.HARD))
        assertEquals(5, SrsEngine.getNextLevelForRating(maxRec, Rating.GOOD))
    }

    @Test
    fun dailyNewLimitAndBonusQuotaWorkCorrectly() {
        val now = 1_760_000_000_000L
        val today = SrsEngine.localDateKey(now, zone)
        val cards = (1..15).map { i -> Card(id = JsonPrimitive(i), front = "Card $i", back = "Back $i") }

        val srsMap = mapOf(
            "1" to SrsRecord(level = 2, dueAt = now + 86_400_000L * 3, lastReviewedAt = now, reps = 1),
            "2" to SrsRecord(level = 1, dueAt = now - 1000L, lastReviewedAt = now - 86_400_000L, reps = 1)
        )
        // 1 mastered (#1), 1 due review (#2), 13 unseen (#3..#15)
        val daily = DailyRecord(date = today, introducedIds = listOf("1", "2", "3", "4", "5"), extraQuota = 0)

        val summary = SrsEngine.getDeckDueSummary(
            cards = cards,
            srsMap = srsMap,
            dailyNewLimit = 5,
            dailyRecord = daily,
            nowMillis = now,
            zoneId = zone
        )
        assertEquals(1, summary.masteredCount)
        assertEquals(1, summary.dueReviewsCount)
        assertEquals(0, summary.newAllowedCount)
        assertEquals(1, summary.dueCount)
        assertTrue(summary.limitReached)

        // Adding +5 bonus quota unlocks 5 more unseen cards
        val summaryWithBonus = SrsEngine.getDeckDueSummary(
            cards = cards,
            srsMap = srsMap,
            dailyNewLimit = 5,
            dailyRecord = daily.copy(extraQuota = 5),
            nowMillis = now,
            zoneId = zone
        )
        assertEquals(5, summaryWithBonus.newAllowedCount)
        assertEquals(6, summaryWithBonus.dueCount)
        assertFalse(summaryWithBonus.limitReached)
    }

    @Test
    fun polishPluralizationHandlesAllCases() {
        assertEquals("1 fiszka", SrsEngine.pluralPl(1, "fiszka", "fiszki", "fiszek"))
        assertEquals("2 fiszki", SrsEngine.pluralPl(2, "fiszka", "fiszki", "fiszek"))
        assertEquals("5 fiszek", SrsEngine.pluralPl(5, "fiszka", "fiszki", "fiszek"))
        assertEquals("12 fiszek", SrsEngine.pluralPl(12, "fiszka", "fiszki", "fiszek"))
        assertEquals("23 fiszki", SrsEngine.pluralPl(23, "fiszka", "fiszki", "fiszek"))
        assertEquals("0 fiszek", SrsEngine.pluralPl(0, "fiszka", "fiszki", "fiszek"))
    }

    @Test
    fun realGitHubPagesDecksParseCleanly() {
        val json = kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
        val repoRoot = java.io.File(System.getProperty("user.dir")!!).parentFile!!.parentFile!!
        val indexFile = java.io.File(repoRoot, "decks/index.json")
        assertTrue("Expected decks/index.json at ${indexFile.absolutePath}", indexFile.exists())

        val catalog = json.decodeFromString<pl.pankrzysztofb.flipka.data.model.CatalogIndex>(
            indexFile.readText(Charsets.UTF_8)
        )
        assertTrue(catalog.decks.isNotEmpty())

        for (meta in catalog.decks) {
            val deckFile = java.io.File(repoRoot, meta.file.removePrefix("./"))
            assertTrue("Expected deck file ${deckFile.absolutePath}", deckFile.exists())
            val deck = json.decodeFromString<pl.pankrzysztofb.flipka.data.model.Deck>(
                deckFile.readText(Charsets.UTF_8)
            )
            assertEquals(meta.id, deck.id)
            assertTrue(deck.cards.isNotEmpty())
            val groupMeta = SrsEngine.getDeckGroupMeta(deck)
            assertTrue(groupMeta.values.isNotEmpty())
            assertTrue(groupMeta.supportsCumulative)
        }
    }
}
