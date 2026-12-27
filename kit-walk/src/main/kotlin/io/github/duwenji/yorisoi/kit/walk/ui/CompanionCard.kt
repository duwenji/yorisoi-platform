package io.github.duwenji.yorisoi.kit.walk.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.duwenji.yorisoi.kit.local.Reading
import io.github.duwenji.yorisoi.kit.mood.Mood
import io.github.duwenji.yorisoi.kit.mood.MoodSceneHeader
import io.github.duwenji.yorisoi.kit.ui.CardLine
import io.github.duwenji.yorisoi.kit.ui.CardSource
import io.github.duwenji.yorisoi.kit.walk.R
import io.github.duwenji.yorisoi.kit.walk.companion.LiveWalk
import io.github.duwenji.yorisoi.kit.walk.companion.Utterance
import io.github.duwenji.yorisoi.kit.walk.companion.WalkCompanion
import io.github.duwenji.yorisoi.kit.walk.material.CueDetail
import kotlinx.coroutines.delay
import io.github.duwenji.yorisoi.kit.ui.CompanionCard as SharedCompanionCard
import io.github.duwenji.yorisoi.kit.local.ui.StudioLabel

/**
 * The companion's latest words, plus live walk figures, floating over the map (platform kit-ui
 * CompanionCard). [onReplay] reads the latest line again; earlier lines open below it. After a
 * walk, [onDismiss] closes the look back. With a [scene], the figures sit on a small picture of
 * the current mood. A channel's line may carry an image and its credit, and a detail the user
 * opens with [onOpen].
 */
@Composable
fun CompanionCard(
    live: LiveWalk?,
    lines: List<Utterance>,
    scene: Mood? = null,
    onOpen: (CueDetail) -> Unit = {},
    onReplay: (Utterance) -> Unit = {},
    onDismiss: (() -> Unit)? = null,
    /** What the user can do with a note or studio of the studio read out (platform kit-studio). */
    studioActions: @Composable (Reading) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val now by produceState(System.currentTimeMillis(), live) {
        while (live != null) {
            value = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val status = if (live != null) {
        stringResource(R.string.card_walking, WalkCompanion.minutes(now - live.startedAt), WalkCompanion.km(live.distanceM), live.spotCount)
    } else {
        stringResource(R.string.card_review)
    }
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    SharedCompanionCard(
        status = status,
        lines = lines.map { u ->
            // An image's credit opens its source, under the image; a text's is only a line.
            CardLine(u.at, u.text, u.spotName, u.credit.takeIf { u.image == null }, u.sources.map { CardSource(it.label, it.url) })
        },
        modifier = modifier,
        header = scene?.let { { MoodSceneHeader(it, status) } },
        waiting = stringResource(R.string.card_waiting),
        // A card in another language has no voice to read it again (platform REQ-LANGUAGES D-9).
        onReplay = if (lines.firstOrNull()?.local?.silent == true) null else ({ onReplay(lines.first()) }),
        onDismiss = onDismiss.takeIf { live == null },
        above = { i -> lines[i].local?.let { StudioLabel(it) } },
        media = { i ->
            lines[i].image?.let { image ->
                Spacer(Modifier.height(4.dp))
                MaterialImage(image, Modifier.fillMaxWidth().heightIn(max = 160.dp).clip(RoundedCornerShape(8.dp)), maxPx = 800)
                MaterialCredit(image, color = faint)
            }
        },
        actions = { i, expanded ->
            val line = lines[i]
            line.detail?.let { detail -> TextButton(onClick = { onOpen(detail) }) { Text(stringResource(R.string.card_more)) } }
            // Opened lines only: a report is written while standing, not in passing.
            if (expanded && line.local == null) line.channel?.let { ReportLink(it, line.at to line.text, stringResource(R.string.card_report)) }
            if (expanded) line.local?.let { studioActions(it) }
        },
    )
}
