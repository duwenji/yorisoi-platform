package io.github.duwenji.yorisoi.core.walk.prompts

import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.NarratorStyle
import io.github.duwenji.yorisoi.core.format.Slot
import io.github.duwenji.yorisoi.core.prompt.CommonPrompts
import io.github.duwenji.yorisoi.core.prompt.PromptTemplates

/**
 * A walking app's prompt pack: its files, named as [WalkPrompts] names them, kept as resources under [resourceDir],
 * and its values for the shared frame (platform TALK-QUALITY P-7). Each app's `:prompts` makes one, as an object,
 * so the files are read from the app's own jar (in the app, the APK).
 *
 * @param frame the app's values for the frame; its `guideLength` is the channel's, given per narration
 *   ([guideSystemVars])
 */
abstract class WalkPromptPack(val resourceDir: String, val frame: CommonPrompts.Frame) {
    /** The prompt files bundled with the pack, with the shared frame's (`common/`). */
    fun fromResources(): PromptTemplates = CommonPrompts.templates { name ->
        val path = "$resourceDir/$name.md"
        val stream = javaClass.classLoader.getResourceAsStream(path)
            ?: throw IllegalArgumentException("No prompt file $path")
        stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    /**
     * Variables for `guide/system`: the channel's slots and the app's values for the shared frame, with the
     * narrator's [style] (platform REQ-NARRATOR-STYLE F-9), already narrowed to what the channel allows, and whether the
     * user is outside the channel's regions ([outsideRegion], REQ-CHANNEL-CONTROLS D-1).
     */
    fun guideSystemVars(
        slot: (Slot) -> String?, length: GuideLength, style: NarratorStyle = NarratorStyle.DEFAULT, outsideRegion: Boolean = false,
    ): Map<String, Any?> =
        frame.copy(guideLength = WalkPrompts.lengthText(length), outsideRegion = outsideRegion).withStyle(style.json).vars() + mapOf(
            "persona" to slot(Slot.GUIDE_PERSONA),
            "focus" to slot(Slot.GUIDE_FOCUS),
        )

    /**
     * Variables for `companion/system`: the channel's slots and the app's values for the shared frame, with the
     * narrator's [style]; [NarratorStyle.DEFAULT] for a safety notice and the closing review (F-11).
     */
    fun companionSystemVars(slot: (Slot) -> String?, style: NarratorStyle = NarratorStyle.DEFAULT, outsideRegion: Boolean = false): Map<String, Any?> =
        frame.copy(outsideRegion = outsideRegion).withStyle(style.json).vars() + mapOf(
            "persona" to slot(Slot.COMPANION_PERSONA),
            "topics" to slot(Slot.COMPANION_TOPICS),
        )
}
