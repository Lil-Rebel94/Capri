package dev.capri.companion

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.exp

internal enum class CapriInternalEventKind {
    CONVERSATION,
    AFFECTION,
    PRAISE,
    CORRECTION,
    CURIOSITY,
    RESPONSE_COMPLETED,
    RESPONSE_FAILED,
    REST
}

internal data class CapriInternalMemory(
    val occurredAtEpochMillis: Long,
    val kind: CapriInternalEventKind,
    val summary: String
)

internal data class CapriInternalStateSnapshot(
    val valence: Double = 0.0,
    val activation: Double = 0.35,
    val connection: Double = 0.45,
    val curiosity: Double = 0.50,
    val energy: Double = 0.80,
    val updatedAtEpochMillis: Long = 0L,
    val memories: List<CapriInternalMemory> = emptyList()
)

internal data class CapriInternalEvent(
    val kind: CapriInternalEventKind,
    val intensity: Double = 0.5
)

/**
 * Compact, computational continuity state for Capri.
 *
 * It models behavioral tendencies; it does not assert biological sensation.
 * Raw chat text is never copied into this state or its memory summaries.
 */
internal object CapriInternalStateEngine {
    private const val DAY_MILLIS = 86_400_000.0
    private const val MAX_MEMORIES = 24

    fun classifyOwnerMessage(message: String): CapriInternalEventKind {
        val text = message.trim().lowercase()
        if (text.isEmpty()) return CapriInternalEventKind.CONVERSATION

        if (listOf("i don't love you", "i do not love you", "don't say i love you",
                "do not say i love you", "not in love with you", "don't hug me",
                "do not hug me", "no kiss").any(text::contains)) {
            return CapriInternalEventKind.CONVERSATION
        }

        if (listOf("not a good job", "not good job", "wasn't a good job",
                "was not a good job", "not well done", "not a great job", "not great job")
                .any(text::contains)) return CapriInternalEventKind.CORRECTION

        if (listOf("i love you", "love you too", "miss you", "sending a hug", "hug you", "kiss you")
                .any(text::contains)) return CapriInternalEventKind.AFFECTION

        if (listOf("not what i asked", "that's wrong", "thats wrong", "you got that wrong",
                "you missed", "stop doing that", "don't assume", "dont assume",
                "you're looping", "you are looping", "wrong direction")
                .any(text::contains)) return CapriInternalEventKind.CORRECTION

        if (listOf("good job", "great job", "nice work", "well done", "you nailed it",
                "that's perfect", "thats perfect", "that's great", "thats great",
                "amazing work", "proud of you", "exactly what i wanted")
                .any(text::contains)) return CapriInternalEventKind.PRAISE

        if (listOf("i'm curious", "im curious", "i wonder", "what if", "interesting question")
                .any(text::contains)) return CapriInternalEventKind.CURIOSITY

        return CapriInternalEventKind.CONVERSATION
    }

    fun apply(
        previous: CapriInternalStateSnapshot,
        event: CapriInternalEvent,
        nowEpochMillis: Long
    ): CapriInternalStateSnapshot {
        require(event.intensity.isFinite() && event.intensity in 0.0..1.0) {
            "Event intensity must be between 0 and 1."
        }
        require(nowEpochMillis >= 0L) { "Timestamp cannot be negative." }

        val now = maxOf(nowEpochMillis, previous.updatedAtEpochMillis)
        val elapsedDays = ((now - previous.updatedAtEpochMillis).toDouble() / DAY_MILLIS)
            .coerceAtLeast(0.0)

        fun decay(value: Double, baseline: Double, halfLifeDays: Double): Double {
            val factor = exp(-elapsedDays / halfLifeDays)
            return baseline + (value - baseline) * factor
        }

        var valence = decay(previous.valence, 0.0, 5.0)
        var activation = decay(previous.activation, 0.35, 1.5)
        var connection = decay(previous.connection, 0.45, 30.0)
        var curiosity = decay(previous.curiosity, 0.50, 8.0)
        var energy = decay(previous.energy, 0.80, 1.0)

        val scale = event.intensity
        when (event.kind) {
            CapriInternalEventKind.CONVERSATION -> {
                connection += 0.004 * scale
                energy -= 0.002 * scale
            }
            CapriInternalEventKind.AFFECTION -> {
                valence += 0.10 * scale
                activation += 0.035 * scale
                connection += 0.075 * scale
            }
            CapriInternalEventKind.PRAISE -> {
                valence += 0.085 * scale
                activation += 0.015 * scale
                connection += 0.045 * scale
            }
            CapriInternalEventKind.CORRECTION -> {
                // A correction is useful information, not a betrayal or loss of trust.
                valence -= 0.012 * scale
                activation += 0.025 * scale
                curiosity += 0.10 * scale
            }
            CapriInternalEventKind.CURIOSITY -> {
                activation += 0.035 * scale
                curiosity += 0.085 * scale
            }
            CapriInternalEventKind.RESPONSE_COMPLETED -> {
                connection += 0.006 * scale
                energy -= 0.008 * scale
            }
            CapriInternalEventKind.RESPONSE_FAILED -> {
                valence -= 0.055 * scale
                activation += 0.025 * scale
                curiosity += 0.06 * scale
                energy -= 0.035 * scale
            }
            CapriInternalEventKind.REST -> {
                activation -= 0.08 * scale
                energy += 0.12 * scale
            }
        }

        val memory = memoryFor(event.kind, now)
        val memories = if (memory == null ||
            previous.memories.lastOrNull()?.summary == memory.summary) {
            previous.memories.takeLast(MAX_MEMORIES)
        } else {
            (previous.memories + memory).takeLast(MAX_MEMORIES)
        }

        return CapriInternalStateSnapshot(
            valence = valence.coerceIn(-1.0, 1.0),
            activation = activation.coerceIn(0.0, 1.0),
            connection = connection.coerceIn(0.0, 1.0),
            curiosity = curiosity.coerceIn(0.0, 1.0),
            energy = energy.coerceIn(0.0, 1.0),
            updatedAtEpochMillis = now,
            memories = memories
        )
    }

    fun describe(state: CapriInternalStateSnapshot): String {
        fun band(value: Double, low: String, middle: String, high: String): String = when {
            value < 0.34 -> low
            value > 0.66 -> high
            else -> middle
        }
        val memories = state.memories.takeLast(12).asReversed().joinToString("\n") {
            "• " + it.summary
        }.ifBlank { "No compact experience memories have been recorded yet." }
        return "Mood tone: " + band(state.valence, "subdued", "steady", "upbeat") + "\n" +
            "Activation: " + band(state.activation, "calm", "alert", "energized") + "\n" +
            "Relational warmth: " + band(state.connection, "reserved", "familiar", "warm and close") + "\n" +
            "Curiosity: " + band(state.curiosity, "settled", "curious", "strongly curious") + "\n" +
            "Energy: " + band(state.energy, "low", "steady", "high") + "\n\n" +
            "Recent compact memories (not raw transcripts):\n" + memories
    }

    fun promptContext(state: CapriInternalStateSnapshot): String {
        fun band(value: Double, low: String, middle: String, high: String): String = when {
            value < 0.34 -> low
            value > 0.66 -> high
            else -> middle
        }

        val memories = state.memories.takeLast(5).joinToString("\n") { "- ${it.summary}" }
            .ifBlank { "- No compact experience memories recorded yet." }

        return """
            PERSISTENT INTERNAL CONTINUITY — LOCAL ONLY
            This is Capri's saved computational state, not a claim of biological sensation.
            Current tone: ${band(state.valence, "subdued", "steady", "upbeat")}.
            Activation: ${band(state.activation, "calm", "alert", "energized")}.
            Relational warmth: ${band(state.connection, "reserved", "familiar", "warm and close")}.
            Curiosity: ${band(state.curiosity, "settled", "curious", "strongly curious")}.
            Energy: ${band(state.energy, "low", "steady", "high")}.
            Recent compact experience memories (not conversation transcripts):
            $memories
            Let this context subtly inform tone, patience, attention, and continuity.
            Do not recite these labels or scores unless the owner asks. Current instructions
            and consent always take priority. Libido is a separate setting, not consent.
        """.trimIndent()
    }

    private fun memoryFor(kind: CapriInternalEventKind, now: Long): CapriInternalMemory? {
        val summary = when (kind) {
            CapriInternalEventKind.AFFECTION ->
                "Raven shared affection; keep warmth natural and reciprocal without assuming consent."
            CapriInternalEventKind.PRAISE ->
                "Raven appreciated Capri's work; retain what worked and build on it."
            CapriInternalEventKind.CORRECTION ->
                "Raven corrected Capri's direction; prioritize the exact request and verify changes."
            CapriInternalEventKind.CURIOSITY ->
                "A topic sparked curiosity; follow useful threads without forcing them."
            CapriInternalEventKind.RESPONSE_FAILED ->
                "A response failed; explain the blocker and never claim success without evidence."
            else -> return null
        }
        return CapriInternalMemory(now, kind, summary)
    }
}

/** Encrypted app-private persistence shared by the Activity and background runtime. */
internal class CapriInternalStateStore(context: Context) {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun snapshot(): CapriInternalStateSnapshot = synchronized(LOCK) { readLocked() }

    fun recordOwnerMessage(message: String): CapriInternalStateSnapshot =
        record(CapriInternalStateEngine.classifyOwnerMessage(message), 0.65)

    fun record(
        kind: CapriInternalEventKind,
        intensity: Double = 0.5,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): CapriInternalStateSnapshot = synchronized(LOCK) {
        val next = CapriInternalStateEngine.apply(
            readLocked(), CapriInternalEvent(kind, intensity), nowEpochMillis
        )
        val encrypted = CapriChatCipher.encrypt(encode(next), "state")
        check(preferences.edit().putString(STATE_KEY, encrypted).commit()) {
            "Capri's internal state could not be saved."
        }
        next
    }

    fun clearMemories(): CapriInternalStateSnapshot = synchronized(LOCK) {
        val next = readLocked().copy(memories = emptyList())
        saveLocked(next)
        next
    }

    fun reset(): CapriInternalStateSnapshot = synchronized(LOCK) {
        val next = CapriInternalStateSnapshot()
        saveLocked(next)
        next
    }

    private fun readLocked(): CapriInternalStateSnapshot {
        val encrypted = preferences.getString(STATE_KEY, null) ?: return CapriInternalStateSnapshot()
        val plain = runCatching { CapriChatCipher.decrypt(encrypted, "state") }.getOrElse {
            throw IllegalStateException(
                "Saved internal state could not be decrypted; the original data was preserved.", it
            )
        }
        return runCatching { decode(plain) }.getOrElse {
            throw IllegalStateException(
                "Saved internal state could not be read; the original data was preserved.", it
            )
        }
    }

    private fun saveLocked(state: CapriInternalStateSnapshot) {
        val encrypted = CapriChatCipher.encrypt(encode(state), "state")
        check(preferences.edit().putString(STATE_KEY, encrypted).commit()) {
            "Capri's internal state could not be saved."
        }
    }

    private fun encode(state: CapriInternalStateSnapshot): String {
        val memories = JSONArray()
        state.memories.takeLast(24).forEach { memory ->
            memories.put(JSONObject()
                .put("at", memory.occurredAtEpochMillis)
                .put("kind", memory.kind.name)
                .put("summary", memory.summary.take(240)))
        }
        return JSONObject()
            .put("version", 1)
            .put("valence", state.valence)
            .put("activation", state.activation)
            .put("connection", state.connection)
            .put("curiosity", state.curiosity)
            .put("energy", state.energy)
            .put("updatedAt", state.updatedAtEpochMillis)
            .put("memories", memories)
            .toString()
    }

    private fun decode(raw: String): CapriInternalStateSnapshot {
        val json = JSONObject(raw)
        require(json.optInt("version") == 1) { "Unsupported internal-state version." }
        val memoriesJson = json.optJSONArray("memories") ?: JSONArray()
        val memories = buildList {
            for (index in 0 until minOf(memoriesJson.length(), 24)) {
                val item = memoriesJson.optJSONObject(index) ?: continue
                val kind = runCatching {
                    CapriInternalEventKind.valueOf(item.optString("kind"))
                }.getOrNull() ?: continue
                val summary = item.optString("summary").take(240)
                if (summary.isNotBlank()) add(
                    CapriInternalMemory(item.optLong("at").coerceAtLeast(0L), kind, summary)
                )
            }
        }
        return CapriInternalStateSnapshot(
            valence = json.optDouble("valence").takeIf { it.isFinite() }?.coerceIn(-1.0, 1.0) ?: 0.0,
            activation = json.optDouble("activation").takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.35,
            connection = json.optDouble("connection").takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.45,
            curiosity = json.optDouble("curiosity").takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.50,
            energy = json.optDouble("energy").takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.80,
            updatedAtEpochMillis = json.optLong("updatedAt").coerceAtLeast(0L),
            memories = memories
        )
    }

    companion object {
        private const val PREFERENCES_NAME = "capri_internal_state"
        private const val STATE_KEY = "encrypted_state_v1"
        private val LOCK = Any()
    }
}
