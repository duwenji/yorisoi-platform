package io.github.duwenji.yorisoi.kit.walk.ui

import io.github.duwenji.yorisoi.kit.walk.R
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import io.github.duwenji.yorisoi.kit.walk.app.WalkApplication
import io.github.duwenji.yorisoi.kit.channel.report.ReportTarget

/**
 * Opens a draft email to whoever answers for the channel (platform AI-ROLES H-11), about one line
 * ([said]: when and what) or the channel as a whole. The user writes it and sends it, or not.
 */
@Composable
fun ReportLink(target: ReportTarget, said: Pair<Long, String>?, label: String) {
    val context = LocalContext.current
    TextButton(onClick = {
        try {
            context.startActivity(mail((context.applicationContext as WalkApplication).profile, target, said))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, context.getString(R.string.report_no_mail_app, target.contact), Toast.LENGTH_LONG).show()
        }
    }) { Text(label) }
}

/** Opens the user's mail app with the draft, to the app's reports (`WalkProfile.report`); nothing is sent until they send it. */
private fun mail(profile: io.github.duwenji.yorisoi.kit.walk.app.WalkProfile, target: ReportTarget, said: Pair<Long, String>?): Intent =
    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(target.contact))
        putExtra(Intent.EXTRA_SUBJECT, profile.report.subject(target, said))
        putExtra(Intent.EXTRA_TEXT, profile.report.body(target, said, profile.versionName))
    }

/** Shown with the AI's narration and its settings: what it says may be wrong (platform AI-ROLES H-15). */
val AI_MAY_BE_WRONG = R.string.ai_may_be_wrong
