package io.github.duwenji.yorisoi.kit.ui

import io.github.duwenji.yorisoi.core.text.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** platform REQ-STUDIO F-31: who receives it, what is sent and what for, for each party. */
class DataSentTest {
    @Test
    fun everyEntrySaysWhoWhenWhatAndWhatForInEachLanguage() {
        for (e in DataSent.entries) for (l in AppLanguage.entries) {
            for (w in listOf(e.service, e.receiver, e.whenSent, e.sent, e.purpose)) assertTrue("$e $l", w.of(l).isNotBlank())
            assertTrue("$e", e.policy?.startsWith("https://") ?: true)
        }
    }

    @Test
    fun whatTheOperatorReceivesComesFirst() {
        val byOperator = DataSent.entries.map { it.byOperator }
        assertEquals(byOperator.sortedDescending(), byOperator)
    }
}
