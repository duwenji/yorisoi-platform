package io.github.duwenji.yorisoi.kit.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** platform REQ-REGIONAL-CHANNELS D-14・D-16: where each installed channel goes in the picker. */
class PickerSectionsTest {
    private val standard = ChannelChoice("std", "標準", "")
    private val tokyo = ChannelChoice("p/tokyo-guide", "東京めぐりガイド", "", limited = true, outside = true)
    private val asakusa = ChannelChoice("p/asakusa-guide", "浅草界隈ガイド", "", limited = true, outside = true)

    private fun ids(list: List<ChannelChoice>) = list.map { it.id }

    @Test
    fun theOneInUseOutsideItsAreaIsNeverUnderTheTitleForAnywhere() {
        val s = pickerSections(listOf(standard, tokyo, asakusa), emptyList(), currentId = tokyo.id, collapseElsewhere = true)
        assertEquals(listOf("std"), ids(s.anywhere))
        assertEquals(listOf("p/tokyo-guide"), ids(s.currentElsewhere))
        assertEquals(listOf("p/asakusa-guide"), ids(s.folded))
        assertTrue(s.hasElsewhere)
    }

    @Test
    fun withoutFoldingTheOneInUseStaysWithTheOthersForOtherAreas() {
        val s = pickerSections(listOf(standard, tokyo, asakusa), emptyList(), currentId = tokyo.id, collapseElsewhere = false)
        assertEquals(listOf("std"), ids(s.anywhere))
        assertTrue(s.currentElsewhere.isEmpty())
        assertEquals(listOf("p/tokyo-guide", "p/asakusa-guide"), ids(s.folded))
    }

    @Test
    fun aRegionalChannelHereIsOnlyInTheFirstSection() {
        val here = tokyo.copy(outside = false)
        val s = pickerSections(listOf(standard, here, asakusa), listOf(here), currentId = here.id, collapseElsewhere = true)
        assertEquals(listOf("std"), ids(s.anywhere))
        assertTrue(s.currentElsewhere.isEmpty())
        assertEquals(listOf("p/asakusa-guide"), ids(s.folded))
    }

    @Test
    fun aChannelUsableAnywhereInUseStaysUnderTheTitleForAnywhere() {
        val s = pickerSections(listOf(standard, asakusa), emptyList(), currentId = standard.id, collapseElsewhere = true)
        assertEquals(listOf("std"), ids(s.anywhere))
        assertTrue(s.currentElsewhere.isEmpty())
        assertEquals(listOf("p/asakusa-guide"), ids(s.folded))
    }

    @Test
    fun noChannelForOtherAreasMeansNoSectionForThem() {
        val s = pickerSections(listOf(standard), emptyList(), currentId = standard.id, collapseElsewhere = true)
        assertFalse(s.hasElsewhere)
    }
}
