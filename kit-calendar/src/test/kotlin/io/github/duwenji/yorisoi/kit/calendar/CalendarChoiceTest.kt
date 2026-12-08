package io.github.duwenji.yorisoi.kit.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CalendarChoiceTest {
    private fun fact(kind: KoyomiKind, name: String, relation: Relation, regions: String? = null) =
        KoyomiFact("${kind.json}:$name:2026-11-15", kind, name, null, LocalDate.of(2026, 11, 15), relation, "説明", regions = regions)

    private val sekki = fact(KoyomiKind.SEKKI, "立冬", Relation.DayOf(9))
    private val kou = fact(KoyomiKind.KOU, "地始凍", Relation.DayOf(3))
    private val shichigosan = fact(KoyomiKind.SEKKU, "七五三", Relation.Today)
    private val rokuyou = fact(KoyomiKind.ROKUYOU, "仏滅", Relation.Today)
    private val moon = fact(KoyomiKind.MOON, "満月", Relation.DaysAhead(1))
    private val bon = fact(KoyomiKind.REGIONAL, "お盆", Relation.Today, regions = "多くの地域")
    private val all = listOf(rokuyou, moon, kou, sekki, shichigosan)

    @Test
    fun `today's festival first, then the pentad and term, the moon, and rokuyou last (F-11)`() {
        assertEquals(shichigosan, CalendarChoice.pick(all, emptySet(), emptySet(), emptySet()))
        assertEquals(kou, CalendarChoice.pick(all, emptySet(), emptySet(), setOf(shichigosan.id)))
        assertEquals(moon, CalendarChoice.pick(all, emptySet(), emptySet(), setOf(shichigosan.id, kou.id, sekki.id)))
        assertEquals(rokuyou, CalendarChoice.pick(all, emptySet(), emptySet(), setOf(shichigosan.id, kou.id, sekki.id, moon.id)))
    }

    @Test
    fun `a kind the channel puts first comes first, one it leaves out never (F-21, F-22)`() {
        assertEquals(rokuyou, CalendarChoice.pick(all, setOf("rokuyou"), emptySet(), emptySet()))
        assertNull(CalendarChoice.pick(listOf(rokuyou), emptySet(), setOf("rokuyou"), emptySet()))
    }

    @Test
    fun `nothing left when every fact was told or left out (F-10, F-12)`() {
        assertNull(CalendarChoice.pick(all, emptySet(), KoyomiKind.entries.map { it.json }.toSet(), emptySet()))
        assertNull(CalendarChoice.pick(all, emptySet(), emptySet(), all.map { it.id }.toSet()))
    }

    @Test
    fun `of two today, the one kept alike everywhere first`() {
        assertEquals(shichigosan, CalendarChoice.pick(listOf(bon, shichigosan), emptySet(), emptySet(), emptySet()))
    }

    @Test
    fun `the next day's facts are other facts - a told id of yesterday doesn't hide them`() {
        val koyomi = Koyomi()
        val day1 = koyomi.on(LocalDate.of(2026, 11, 15)).single { it.kind == KoyomiKind.ROKUYOU }
        val day2 = koyomi.on(LocalDate.of(2026, 11, 16)).single { it.kind == KoyomiKind.ROKUYOU }
        assertNotEquals(day1.id, day2.id)
        assertEquals(day2, CalendarChoice.pick(listOf(day2), emptySet(), emptySet(), setOf(day1.id)))
    }

    @Test
    fun `the prompt's calendar variables say how sure the fact is (F-13, F-17)`() {
        val v = CalendarChoice.vars(sekki)
        assertEquals("立冬", v["name"])
        assertEquals("11月15日から9日目", v["when"])
        assertEquals(true, v["fixed"])
        assertEquals(null, v["rokuyou"])
        assertEquals(true, CalendarChoice.vars(rokuyou)["rokuyou"])
        assertEquals(true, CalendarChoice.vars(rokuyou)["tradition"])
        assertEquals("多くの地域", CalendarChoice.vars(bon)["regional"])
        assertEquals("今日（11月15日）", CalendarChoice.vars(shichigosan)["when"])
        assertEquals("あと1日（11月15日）", CalendarChoice.vars(moon)["when"])
    }
}
