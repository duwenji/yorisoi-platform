package io.github.duwenji.yorisoi.kit.llm

import io.github.duwenji.yorisoi.core.prompt.CommonPrompts
import io.github.duwenji.yorisoi.core.prompt.PromptTemplates
import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.LanguageCheck
import org.json.JSONException
import org.json.JSONObject
import kotlin.coroutines.cancellation.CancellationException

/** A sentence the reviewer found (platform TALK-QUALITY C-2): `fact` or `env`, and why. */
/** A sentence the reviewer found, and what it quotes from what was given as saying the same (TALK-QUALITY C-2). */
data class Issue(val text: String, val kind: String, val why: String, val quote: String = "")

/**
 * A narration made and looked at before it is said (TALK-QUALITY C-1〜C-4・C-7).
 *
 * @param text what may be said: the last draft without the sentences still found, or the first one's when that had fewer
 * @param rewrites how many times the narration was rewritten
 * @param reviewed whether the reviewer looked at it at least once (false: only the machine's check, C-5)
 * @param removed the sentences taken out, by the machine (C-7) or because they were still found (C-4)
 */
data class Reviewed(val text: String, val rewrites: Int, val reviewed: Boolean, val removed: List<String>)

/** For the developer's record (C-11): each draft, what the reviewer found in it, what was removed, how long it took. */
data class ReviewRecord(
    val purpose: Purpose,
    val drafts: List<String>,
    val issues: List<List<Issue>>,
    val removed: List<String>,
    val reviewed: Boolean,
    val ms: Long,
)

/** Makes one narration: the AI's call, as [AiGateway.generateFor]. */
fun interface Narrator {
    suspend fun generate(purpose: Purpose, system: String, user: String, reviewOf: String?): Generated
}

/**
 * The maker and the reviewer (TALK-QUALITY 第 2 部): the maker writes, the machine takes out sentences with
 * years and sects the request didn't give (C-7), the reviewer lists the sentences that assert what wasn't given or
 * go against the situation (C-2), and the maker rewrites only those (C-3), until the reviewer finds nothing or
 * [maxRounds] rewrites are done (C-4・C-12). A bundle of chats is reviewed and rewritten whole (S-7).
 *
 * Kept talk is made this way ahead of time (C-5 ①〜③); a spot's narration made as the user comes to it is reviewed once
 * and not rewritten (C-5 ④); talk that answers an event right away isn't reviewed (C-6).
 *
 * A first draft not in the app's [language] is asked for again once in it, and isn't reviewed (C-13): a review
 * and rewrites of it would keep its language. A rewrite not in the app's language is left out.
 */
class ContentReview(
    private val narrator: Narrator,
    private val maxRounds: () -> Int,
    private val templates: PromptTemplates = CommonPrompts.templates { error("ContentReview reads only the shared frame: $it") },
    private val clock: () -> Long = System::currentTimeMillis,
    private val language: () -> AppLanguage = { AppLanguage.JA },
) {
    constructor(gateway: AiGateway) : this(Narrator(gateway::generateFor), gateway::reviewMaxRounds, language = { gateway.language() })

    /** Hears of every narration reviewed, for the developer's record (C-11). */
    var onReviewed: (ReviewRecord) -> Unit = {}

    /**
     * The narration for [system] and [user], reviewed. The first call is the one that counts; reviews and rewrites
     * carry its number (C-10). A failing review, one whose reply can't be read (C-14) or a failing rewrite ends the rounds with what was found so far.
     *
     * @param rewrite whether what the reviewer finds is rewritten (C-3); when not, it is looked at once and the
     * sentences found are taken out (C-5 ④). With no rounds (C-12) it isn't looked at either way.
     * @throws AiUnavailableException, [LanguageChangedException] or the service's failure, from the first call or a rewrite
     */
    suspend fun make(purpose: Purpose, system: String, user: String, rewrite: Boolean = true): Reviewed {
        val started = clock()
        val first = narrator.generate(purpose, system, user, null)
        val removed = mutableListOf<String>()
        fun machine(text: String): String = GroundingCheck.withoutUngrounded(text, user).let { (kept, dropped) -> removed += dropped; kept }
        val lang = language()
        fun offLanguage(text: String) = LanguageCheck.isOff(text, lang)

        var opening = first.text
        var inLanguage = !offLanguage(opening)
        if (!inLanguage) {
            val again = try {
                narrator.generate(purpose, system, "$user\n\n$LANGUAGE_AGAIN", first.reviewId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: LanguageChangedException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (again != null && !offLanguage(again.text)) { opening = again.text; inLanguage = true }
        }
        val drafts = mutableListOf(machine(opening))
        val issues = mutableListOf<List<Issue>>()
        val rounds = if (inLanguage) maxRounds().coerceIn(0, MAX_ROUNDS) else 0
        var reviewed = false
        if (rounds > 0) {
            while (true) {
                val found = try {
                    review(user, drafts.last(), first.reviewId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LanguageChangedException) {
                    throw e
                } catch (e: Exception) {
                    break
                } ?: break
                reviewed = true
                issues += found
                if (found.isEmpty() || issues.size > rounds || !rewrite) break
                val rewritten = try {
                    narrator.generate(purpose, system, rewriteRequest(user, drafts.last(), found), first.reviewId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LanguageChangedException) {
                    throw e
                } catch (e: Exception) {
                    break
                }
                if (offLanguage(rewritten.text)) break
                drafts += machine(rewritten.text)
            }
        }
        val text = settle(drafts, issues, removed)
        onReviewed(ReviewRecord(purpose, drafts.toList(), issues.toList(), removed.toList(), reviewed, clock() - started))
        return Reviewed(text, drafts.size - 1, reviewed, removed.toList())
    }

    /**
     * What may be said (C-4): the last reviewed draft when nothing was found in it; otherwise the draft with the fewest
     * found (the first one on a tie with the last, since rewrites can bring new mistakes), without those sentences.
     */
    private fun settle(drafts: List<String>, issues: List<List<Issue>>, removed: MutableList<String>): String {
        if (issues.isEmpty()) return drafts.last()
        val last = issues.lastIndex
        if (issues[last].isEmpty()) return drafts[last]
        val best = issues.indices.minWith(compareBy<Int> { issues[it].size }.thenBy { if (it == 0) 0 else 1 })
        val drop = issues[best].map { it.text }
        removed += drop
        val text = GroundingCheck.remove(drafts[best], drop)
        return text.ifBlank { GroundingCheck.remove(drafts[0], issues[0].map { it.text }) }
    }

    /** What the reviewer finds in [draft], or null when its reply can't be read (C-14). */
    private suspend fun review(given: String, draft: String, reviewOf: String?): List<Issue>? {
        val user = templates.render(CommonPrompts.Review.USER, mapOf("given" to given, "draft" to draft))
        val reply = narrator.generate(Purpose.REVIEW, templates.render(CommonPrompts.Review.SYSTEM), user, reviewOf).text
        return parseIssues(reply)?.filter { it.text.isNotBlank() && it.text.trim() in draft && !given(it, given) }
    }

    private fun rewriteRequest(user: String, draft: String, found: List<Issue>): String =
        user + "\n\n" + templates.render(
            CommonPrompts.Review.REWRITE,
            mapOf("draft" to draft, "issues" to found.map { mapOf("text" to it.text, "why" to it.why) }),
        )

    companion object {
        /** Added to the request when the first draft wasn't in the app's language (C-13). */
        const val LANGUAGE_AGAIN = "前の答えは、指定の言語で書かれていませんでした。同じ内容を、指定の言語で書き直してください。"

        /** The most rewrites the relay may ask for (C-12). */
        const val MAX_ROUNDS = 5

        /**
         * A fact or an evaluation the reviewer itself quotes what was given for, the quote really in [given], is no issue
         * (TALK-QUALITY C-2): what only the 参考の文章 say is kept. A sentence at odds with the situation stays one.
         */
        fun given(issue: Issue, given: String): Boolean {
            if (issue.kind != "fact" && issue.kind != "eval") return false
            val quote = issue.quote.filterNot(Char::isWhitespace)
            return quote.length >= MIN_QUOTE && quote in given.filterNot(Char::isWhitespace)
        }

        /** The shortest quote taken as one: a word or two would be found anywhere. */
        private const val MIN_QUOTE = 4

        /**
         * What the reviewer found (C-2), or null when its reply can't be read: that isn't "nothing found" (C-14). A
         * reply whose JSON is slightly broken is read field by field: Qwen3 now and then writes a brace too many
         * (`"why": "…"}}, {`) or loses a colon (`"why", "…"`), about one reply in twenty on 2026-12-27.
         */
        fun parseIssues(reply: String): List<Issue>? {
            val start = reply.indexOf('{')
            if (start < 0) return null
            val end = reply.lastIndexOf('}')
            if (end > start) {
                try {
                    val list = JSONObject(reply.substring(start, end + 1)).optJSONArray("issues") ?: return null
                    return (0 until list.length()).mapNotNull { i ->
                        list.optJSONObject(i)?.let { issue(it.optString("text"), it.optString("kind"), it.optString("why"), it.optString("quote")) }
                    }
                } catch (e: JSONException) {
                    // Read below.
                }
            }
            val body = reply.substring(start)
            return salvage(body).ifEmpty { if (NOTHING_FOUND.containsMatchIn(body)) emptyList() else null }
        }

        private val NOTHING_FOUND = Regex("\"issues\"\\s*:\\s*\\[\\s*]")

        private val FIELDS = setOf("text", "kind", "quote", "why")

        private fun issue(text: String, kind: String, why: String, quote: String) = Issue(text.trim(), kind, why, quote.trim())

        /** The issues in [json] by its strings alone: a field's name, then its value; each `text` starts another issue. */
        private fun salvage(json: String): List<Issue> {
            val found = mutableListOf<MutableMap<String, String>>()
            var field: String? = null
            for (s in strings(json)) {
                val name = field
                when {
                    // The name again (`"why", "why": "…"`) is still the name.
                    name == null || s == name -> if (s in FIELDS) {
                        if (name == null && s == "text") found += mutableMapOf<String, String>()
                        field = s
                    }
                    else -> {
                        found.lastOrNull()?.putIfAbsent(name, s)
                        field = null
                    }
                }
            }
            return found.filter { !it["text"].isNullOrBlank() }
                .map { issue(it.getValue("text"), it["kind"].orEmpty(), it["why"].orEmpty(), it["quote"].orEmpty()) }
        }

        /** The strings in [json], unescaped. A quote mark ends one only before `,` `:` `}` `]` or the end; one cut off is left out. */
        private fun strings(json: String): List<String> {
            val out = mutableListOf<String>()
            var i = json.indexOf('"')
            while (i >= 0) {
                val s = StringBuilder()
                var at = i + 1
                var closed = false
                while (at < json.length && !closed) {
                    val c = json[at]
                    when {
                        c == '\\' && at + 1 < json.length -> {
                            val e = json[at + 1]
                            val code = if (e == 'u' && at + 6 <= json.length) json.substring(at + 2, at + 6).toIntOrNull(16) else null
                            when {
                                code != null -> { s.append(code.toChar()); at += 4 }
                                e == 'n' -> s.append('\n')
                                e == 't' -> s.append('\t')
                                e == 'r' -> s.append('\r')
                                else -> s.append(e)
                            }
                            at += 2
                        }
                        c == '"' && endsString(json, at + 1) -> { closed = true; at++ }
                        else -> { s.append(c); at++ }
                    }
                }
                if (closed) out += s.toString()
                i = json.indexOf('"', at)
            }
            return out
        }

        private fun endsString(json: String, from: Int): Boolean {
            val next = (from until json.length).firstOrNull { !json[it].isWhitespace() } ?: return true
            return json[next] in ",:}]"
        }
    }
}
