package io.github.duwenji.yorisoi.kit.walk.companion

import io.github.duwenji.yorisoi.kit.geo.Geohash
import io.github.duwenji.yorisoi.kit.local.CellList
import io.github.duwenji.yorisoi.kit.local.LocalApi
import io.github.duwenji.yorisoi.kit.local.LocalFeed
import io.github.duwenji.yorisoi.kit.local.LocalMemory
import io.github.duwenji.yorisoi.kit.local.LocalSettings
import io.github.duwenji.yorisoi.kit.local.Ref
import io.github.duwenji.yorisoi.kit.local.Studio
import io.github.duwenji.yorisoi.kit.local.StudioKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration
import java.time.Instant

/** What is chosen is said: a studio counts as heard once chosen (kit-local-materials), so it is chosen only with the turn to talk. */
class TalkTurnTest {
    @get:Rule val tmp = TemporaryFolder()

    private val now = Instant.parse("2026-10-31T03:00:00Z")
    private val lat = 35.7275
    private val lon = 139.7671
    private val heard = mutableListOf<Ref>()
    private val said = mutableListOf<String>()

    private val api = object : LocalApi {
        override suspend fun cells(cells: List<String>, notes: Boolean, studios: Set<StudioKind>) = CellList(
            emptyList(),
            listOf(Studio("P1", "谷中銀座商店会", "event", "豆まきをします", null, listOf(Geohash.encode(lat, lon, 6)), now.minus(Duration.ofHours(1)), now.plus(Duration.ofDays(1)), null)),
            now, 300,
        )

        override suspend fun reactions(heard: List<Ref>, opened: List<Ref>, liked: List<String>) {
            this@TalkTurnTest.heard += heard
        }
    }

    private fun feed() = LocalFeed(api, LocalMemory(File(tmp.root, "m.json")), null, { LocalSettings(true, true, true, 1) }, { now })

    private suspend fun TalkTurn.tick(feed: LocalFeed) = firstShown(
        fires = { listOf("studio") },
        present = { listOfNotNull(feed.nextStudio()) },
        nothing = {},
        show = { _, shown -> shown.forEach { said += it.spoken } },
    )

    @Test
    fun `a studio that comes up while the AI is being waited for is left for the next gap, and not counted`() = runBlocking {
        val feed = feed().also { it.onLocation(lat, lon) }
        val turn = TalkTurn()
        val ai = CompletableDeferred<Unit>()
        val chat = launch(start = CoroutineStart.UNDISPATCHED) { turn.take { ai.await(); said += "雑談" } }
        val shown = turn.tick(feed)
        feed.finish()
        assertEquals(emptyList<Ref>(), heard)
        assertFalse(shown)

        ai.complete(Unit)
        chat.join()
        assertTrue(turn.tick(feed))
        assertEquals(listOf("雑談", "谷中銀座商店会からのお知らせです。豆まきをします"), said)
        feed.finish()
        assertEquals(listOf(Ref.studio("P1")), heard)
    }

    @Test
    fun `what comes up while a cue is being chosen waits, and the first cue with something is shown`() = runBlocking {
        var busy = 0
        val turn = TalkTurn { busy++ }
        val slow = CompletableDeferred<Unit>()
        val nothing = mutableListOf<String>()
        val shown = mutableListOf<String>()
        val tick = launch(start = CoroutineStart.UNDISPATCHED) {
            turn.firstShown(
                fires = { listOf("empty", "full", "later") },
                present = { slow.await(); if (it == "empty") emptyList() else listOf(it) },
                nothing = { nothing += it },
                show = { _, items -> shown += items },
            )
        }
        turn.take { shown += "spot" }
        slow.complete(Unit)
        tick.join()
        assertEquals(listOf("empty"), nothing)
        assertEquals(listOf("full"), shown)
        assertEquals(1, busy)
        turn.take { shown += "spot" }
        assertEquals(listOf("full", "spot"), shown)
    }
}
