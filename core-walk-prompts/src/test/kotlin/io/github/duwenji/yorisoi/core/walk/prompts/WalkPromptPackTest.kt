package io.github.duwenji.yorisoi.core.walk.prompts

import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.Slot
import io.github.duwenji.yorisoi.core.prompt.CommonPrompts
import io.github.duwenji.yorisoi.core.text.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalkPromptPackTest {
    private object TestPack : WalkPromptPack(
        "testpack/prompts",
        CommonPrompts.Frame(CommonPrompts.Mode.WALK, "聞いている", "旅の連れ", "名所", maxChars = 80, guideLength = ""),
    )

    @Test
    fun `a pack reads its own files under its folder, with the frame's values and the channel's slots`() {
        val slot: (Slot) -> String? = { if (it == Slot.GUIDE_PERSONA) "案内人" else null }
        val vars = TestPack.guideSystemVars(slot, GuideLength.SHORT)
        assertEquals("旅の連れ・名所・100〜150字程度、1〜2段落・案内人", TestPack.fromResources().render(WalkPrompts.Guide.SYSTEM, vars).trim())
        assertNull(vars["focus"])
        assertEquals("旅の連れ", TestPack.companionSystemVars(slot)["companion_role"])
    }

    @Test
    fun `fallbacks in another language are under the language's folder`() {
        assertEquals("fallback/companion/start", WalkPrompts.Fallback.of(WalkPrompts.Fallback.companion(WalkPrompts.Event.START), AppLanguage.JA))
        assertEquals("fallback/en/guide", WalkPrompts.Fallback.of(WalkPrompts.Fallback.GUIDE, AppLanguage.EN))
    }

    @Test
    fun `a break's part is never longer than the guide's length says`() {
        for (l in GuideLength.entries) {
            val most = Regex("〜(\\d+)字").find(WalkPrompts.lengthText(l))!!.groupValues[1].toInt()
            assertEquals(most, WalkPrompts.lengthMaxChars(l))
        }
    }
}
