package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.prompt.CommonPrompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-REQUESTS F-1・F-13: the AI is asked for the values [Request.parse] knows, spelled the same. */
class RequestPromptTest {
    private val prompt = CommonPrompts.read(CommonPrompts.Request.SYSTEM)

    @Test
    fun `the prompt lists every kind, and no other`() {
        val listed = Regex("""(?m)^- ([a-z_]+): """).findAll(prompt.substringAfter("# 種類").substringBefore("# 条件"))
            .map { it.groupValues[1] }.toList()
        assertEquals(RequestKind.entries.map { it.code }, listed)
    }

    @Test
    fun `the prompt lists every condition and cuisine`() {
        val conditions = prompt.substringAfter("# 条件").substringBefore("# 近さ")
        for (code in listOf("cuisine", "wheelchair", "outdoor", "takeaway", "no_smoking")) {
            assertTrue(code, conditions.contains("- $code: "))
            assertTrue(code, RequestCondition.of(code, "ramen") != null)
        }
        val cuisines = conditions.substringAfter("value は次のどれか: ").substringBefore("（").split(", ").map { it.trim() }
        assertEquals(CuisineKind.entries.map { it.code }, cuisines)
    }
}
