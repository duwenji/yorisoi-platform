package io.github.duwenji.yorisoi.kit.llm

import io.github.duwenji.yorisoi.core.agent.AgentTools
import io.github.duwenji.yorisoi.core.agent.PreparerModel
import io.github.duwenji.yorisoi.core.agent.Reply
import io.github.duwenji.yorisoi.core.agent.ToolDef
import io.github.duwenji.yorisoi.core.agent.Turn
import io.github.duwenji.yorisoi.core.prompt.CommonPrompts
import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.JapaneseHan
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.localized
import kotlin.coroutines.cancellation.CancellationException

/**
 * How the AI is reached (API-AI-RELAY R-1): the operator's AI through its relay, paid by the
 * operator up to its daily limit, or the user's own key straight to the service they chose.
 */
enum class AiRoute { OPERATOR, OWN_KEY }

/**
 * The app's AI settings as the gateway needs them: the route and, for the user's own key, the
 * service, key and model, and how many calls a day it may make (null for no limit; AI-ROLES H-9).
 */
data class AiConnection(
    val route: AiRoute,
    val provider: Provider = Provider.CLAUDE,
    val apiKey: String = "",
    val model: String = provider.defaultModel,
    val baseUrl: String = provider.defaultBaseUrl,
    val dailyLimit: Int? = null,
    /** The preparer's model on the user's own key; blank for the same as [model] (platform AGENT A-46). */
    val agentModel: String = "",
) {
    /** The model the preparer runs on with the user's own key. */
    val preparerModel: String get() = agentModel.ifBlank { model }

    /** Whether a call can be made: the build has a relay, or the key, model and address are set. */
    fun isConfigured(operatorAvailable: Boolean): Boolean = when (route) {
        AiRoute.OPERATOR -> operatorAvailable
        AiRoute.OWN_KEY -> apiKey.isNotBlank() && model.isNotBlank() && (provider == Provider.CLAUDE || baseUrl.isNotBlank())
    }

    /** The model named beside what the AI said: the service's own for a user's key. */
    val name: String get() = if (route == AiRoute.OPERATOR) operatorAiName else model

    companion object {
        /** The operator's AI, as named in Japanese. */
        const val OPERATOR_AI_NAME = "運営の AI"

        /** The operator's AI, as named in the app's language (REQ-LANGUAGES F-4). */
        val operatorAiName: String get() = localized(OPERATOR_AI_NAME, "Operator's AI", "运营方的 AI", "운영자의 AI")
    }
}

/**
 * One call to the AI service, for the developer's record: what was asked, what came back (or why
 * nothing did) and how long it took. [violation] is what [OutputCheck] found.
 */
data class AiCall(
    val kind: String,
    val model: String,
    val system: String,
    val user: String,
    val reply: String?,
    val error: String?,
    val violation: String?,
    val ms: Long,
)

/** No call was made: no AI is set up, or today's limit is reached. */
class AiUnavailableException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

/**
 * The app's language changed while the AI was writing: the reply is in the one asked for before, so it isn't
 * used (REQ-LANGUAGES F-2). The call was made and counted.
 */
class LanguageChangedException(val askedIn: AppLanguage, val now: AppLanguage) :
    IllegalStateException("The app's language changed from ${askedIn.tag} to ${now.tag} while the AI was writing")

/**
 * The AI, however the app reaches it: the operator's [relay] (null in a build without one) or the
 * user's own key, within the day's limit (the relay's on the operator's AI, [usage] on the user's
 * key), with the stage directions the AI slips in taken out. The app writes the prompts and
 * decides what to do with a reply [OutputCheck] finds unusable.
 *
 * @param connection read at each call, so a change in the settings applies at once
 */
class AiGateway(
    private val connection: () -> AiConnection,
    private val usage: AiUsage,
    private val relay: RelayClient?,
) {
    private var client: Pair<AiConnection, LlmClient>? = null

    /** Hears of every call made, for the developer's record. */
    var onCall: (AiCall) -> Unit = {}

    /**
     * The app's language, read at each call (REQ-LANGUAGES D-5・F-2・F-9): every reply but the preparer's hints is
     * asked for in it, by adding [AppLanguage.instruction] at the end of the system prompt and [AppLanguage.reminder]
     * at the end of the request, and a reply mostly in another language is recorded as unusable. When it is no longer the same once the reply comes back, the
     * reply isn't returned ([LanguageChangedException], F-2).
     */
    var language: () -> AppLanguage = { Languages.current }

    /**
     * The names around and their readings in kana (PLACE-READINGS P-5, the table speech uses): when the reply is in
     * English or Korean, the names of it in the request are given with their readings ([AppLanguage.readingsNote],
     * REQ-LANGUAGES D-15), so that the AI doesn't guess them from the kanji.
     */
    @Volatile
    var readings: Map<String, String> = emptyMap()

    val isConfigured: Boolean get() = connection().isConfigured(relay != null)

    /** Whether today's calls reached the limit (AI-ROLES H-9, API-AI-RELAY R-2). */
    fun limitReached(): Boolean {
        val c = connection()
        return when (c.route) {
            AiRoute.OPERATOR -> relay?.quota?.value?.exhausted() == true
            AiRoute.OWN_KEY -> usage.reached(c.dailyLimit)
        }
    }

    /**
     * The most rewrites after a review (platform TALK-QUALITY C-12): [reviewRoundsOverride] when the developer
     * set one, the relay's on the operator's AI, else [DEFAULT_REVIEW_ROUNDS].
     */
    fun reviewMaxRounds(): Int = reviewRoundsOverride
        ?: (if (connection().route == AiRoute.OPERATOR) relay?.reviewMaxRounds?.value else null)
        ?: DEFAULT_REVIEW_ROUNDS

    /** The developer's choice of [reviewMaxRounds] (developer mode), or null for the relay's or the default. */
    @Volatile var reviewRoundsOverride: Int? = null

    /**
     * The AI's reply to [system] and [user], without stage directions and Markdown marks.
     *
     * @throws AiUnavailableException when no AI is set up or today's limit is reached (on the relay too)
     * @throws LanguageChangedException when the app's language changed while the AI was writing (not for hints)
     */
    suspend fun generate(purpose: Purpose, system: String, user: String): String = generateFor(purpose, system, user).text

    /**
     * [generate], with the relay's number for the narration (C-10). With [reviewOf], a review or a rewrite of that
     * narration: not counted on the user's own key either. A review's reply is the reviewer's JSON, in no language.
     */
    suspend fun generateFor(purpose: Purpose, system: String, user: String, reviewOf: String? = null): Generated {
        val c = connection()
        if (!c.isConfigured(relay != null)) throw AiUnavailableException("No AI service is set up")
        val uncounted = reviewOf != null || purpose == Purpose.REVIEW
        if (!uncounted && (limitReached() || !takeCall(c))) throw AiUnavailableException("The daily limit of AI calls is reached")
        // Hints are notes for the narrator, in whatever language the pages are (D-10); a review and a request are JSON.
        val data = purpose == Purpose.REVIEW || purpose == Purpose.REQUEST
        val spokenIn = if (purpose == Purpose.HINTS || data) AppLanguage.JA else language()
        val prompt = (if (data) null else spokenIn.instruction)?.let { "$system\n\n$it" } ?: system
        // The marks are asked for in the system prompt (a narration's 「続き：」) or in the request (a bundle's 「1-1：」).
        // Names are looked for in the request only: an example in the instructions was taken for where the user is.
        val named = (if (data) null else spokenIn.readingsNote(user, readings))?.let { "$user\n\n$it" } ?: user
        val asked = (if (data) null else spokenIn.reminder("$system\n$user"))?.let { "$named\n\n$it" } ?: named
        val startedAt = System.currentTimeMillis()
        val kind = if (reviewOf != null && purpose != Purpose.REVIEW) "rewrite" else purpose.name.lowercase()
        fun report(reply: String?, error: String?) = onCall(
            // Hints are written as a list on purpose: only speech counts as notes. A review and a request are JSON, not speech.
            AiCall(
                kind, c.name, prompt, asked, reply, error,
                reply?.takeUnless { data }?.let { OutputCheck.violation(it, spokenIn) }
                    ?.takeUnless { purpose == Purpose.HINTS && it == OutputCheck.NOTES },
                System.currentTimeMillis() - startedAt,
            ),
        )
        val generated = try {
            clientFor(c).generateFor(prompt, asked, purpose, reviewOf)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            report(null, "${e.javaClass.simpleName}: ${e.message}")
            // The relay's count ran out before ours: the same as reaching the limit here.
            if (e is RelayException && e.code == "daily_limit_reached") throw AiUnavailableException("The daily limit of AI calls is reached", e)
            throw e
        }
        val text = generated.text
        // Recorded as the AI wrote it, so stage directions and marks it slipped in can still be counted.
        val now = language()
        if (purpose != Purpose.HINTS && !data && now != spokenIn) {
            val changed = LanguageChangedException(spokenIn, now)
            report(text, changed.message)
            throw changed
        }
        report(text, null)
        // A simplified character now and then slips into Japanese (「博物馆」): put back to the Japanese form.
        val spoken = OutputCheck.spoken(text).let { if (spokenIn == AppLanguage.JA) JapaneseHan.fromSimplified(it) else it }
        return Generated(if (data) text else spoken, generated.reviewId)
    }

    /**
     * The user's [words] turned into a request (platform REQ-REQUESTS F-13): the AI's reply to the fixed prompt
     * core-prompt `common/request/system`, JSON for kit-requests `RequestReply` to read. Only the words are sent, never
     * where the user is (D-8). Counted like any call (D-11, F-16); the words are cut at [MAX_REQUEST_CHARS].
     *
     * @throws AiUnavailableException when no AI is set up or today's limit is reached
     */
    suspend fun readRequest(words: String): String =
        generate(Purpose.REQUEST, requestPrompt, words.codePoints().limit(MAX_REQUEST_CHARS.toLong()).toArray().let { String(it, 0, it.size) })

    private val requestPrompt: String by lazy {
        CommonPrompts.templates { error("The request prompt reads only the shared frame: $it") }.render(CommonPrompts.Request.SYSTEM)
    }

    /**
     * The preparer (platform AGENT A-10・A-16・A-46) on today's route: the operator's relay (its model for the
     * use `agent`), or the user's own key with [AiConnection.preparerModel]. Each call counts as one call of the
     * day, like [generate]; the caller keeps the preparer within its share of them (A-33). Null when no AI is set up.
     */
    fun preparer(tools: AgentTools): PreparerModel? {
        val c = connection()
        if (!c.isConfigured(relay != null)) return null
        val model: PreparerModel = when (c.route) {
            AiRoute.OPERATOR -> relay?.let { r -> PreparerModel { s, turns, t, must -> r.agent(s, turns, t, must, tools.version) } } ?: return null
            AiRoute.OWN_KEY -> when (c.provider) {
                Provider.CLAUDE -> ClaudeToolModel(c.apiKey, c.preparerModel)
                else -> OpenAiToolModel(c.baseUrl, c.apiKey, c.preparerModel)
            }
        }
        return PreparerModel { system, turns, offered, mustUse -> counted(c, system, turns, offered) { model.call(system, turns, offered, mustUse) } }
    }

    private suspend fun counted(c: AiConnection, system: String, turns: List<Turn>, offered: List<ToolDef>, call: suspend () -> Reply): Reply {
        if (limitReached() || !takeCall(c)) throw AiUnavailableException("The daily limit of AI calls is reached")
        val startedAt = System.currentTimeMillis()
        val asked = (turns.lastOrNull() as? Turn.Answers)?.answers?.joinToString("\n") { it.text } ?: (turns.lastOrNull() as? Turn.Input)?.text.orEmpty()
        fun report(reply: String?, error: String?) = onCall(
            AiCall("agent", if (c.route == AiRoute.OPERATOR) c.name else c.preparerModel, system, asked, reply, error, null, System.currentTimeMillis() - startedAt),
        )
        return try {
            call().also { r -> report(r.uses.joinToString("\n") { "${it.name} ${it.input}" }.ifEmpty { "（道具なし: ${offered.joinToString { it.name }}）" }, null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            report(null, "${e.javaClass.simpleName}: ${e.message}")
            if (e is RelayException && e.code == "daily_limit_reached") throw AiUnavailableException("The daily limit of AI calls is reached", e)
            throw e
        }
    }

    /** Counts a call on the user's own key against their limit; the relay counts the operator's AI. */
    private fun takeCall(c: AiConnection): Boolean = c.route == AiRoute.OPERATOR || usage.tryUse(c.dailyLimit)

    @Synchronized
    private fun clientFor(c: AiConnection): LlmClient {
        if (c.route == AiRoute.OPERATOR) return relay ?: error("This build has no relay")
        client?.let { (was, made) -> if (was == c) return made }
        return createClient(c).also { client = c to it }
    }

    companion object {
        /** The most rewrites after a review when the relay hasn't said, and on the user's own key (C-12). */
        const val DEFAULT_REVIEW_ROUNDS = 3

        /** The most characters of the user's words sent to be read as a request (API-AI-RELAY: `request` takes 500). */
        const val MAX_REQUEST_CHARS = 500

        /** A client for the user's own key ([AiRoute.OWN_KEY]). */
        fun createClient(c: AiConnection): LlmClient = when (c.provider) {
            Provider.CLAUDE -> ClaudeClient(c.apiKey, c.model)
            else -> OpenAiCompatibleClient(c.baseUrl, c.apiKey, c.model)
        }
    }
}
