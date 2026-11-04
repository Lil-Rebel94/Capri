package dev.capri.companion

/**
 * Local-only inbox operations. The caller supplies persistence; this class never
 * opens a network connection or invokes a model.
 */
class CapriPreferenceInboxStore(
    private val readEncoded: () -> String,
    private val writeEncoded: (String) -> Unit,
    private val maxItems: Int = 100
) {
    init {
        require(maxItems > 0)
    }

    fun all(): List<CapriPreferenceSubmission> = runCatching {
        CapriPreferenceSubmissionCodec.decodeAll(readEncoded())
    }.getOrDefault(emptyList())

    fun add(item: CapriPreferenceSubmission): List<CapriPreferenceSubmission> {
        val updated = (all().filterNot { it.id == item.id } + item)
            .takeLast(maxItems)
        persist(updated)
        return updated
    }

    fun update(item: CapriPreferenceSubmission): Boolean {
        val current = all()
        val existing = current.firstOrNull { it.id == item.id } ?: return false
        require(item.originalText == existing.originalText) {
            "The original user submission must remain unchanged."
        }
        require(item.createdAtEpochMs == existing.createdAtEpochMs) {
            "The original submission timestamp must remain unchanged."
        }
        persist(current.map { if (it.id == item.id) item else it })
        return true
    }

    fun delete(id: String): Boolean {
        val current = all()
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return false
        persist(updated)
        return true
    }

    fun clear() = persist(emptyList())

    private fun persist(items: List<CapriPreferenceSubmission>) {
        writeEncoded(CapriPreferenceSubmissionCodec.encodeAll(items))
    }
}
