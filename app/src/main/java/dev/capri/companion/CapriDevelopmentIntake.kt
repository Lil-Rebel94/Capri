package dev.capri.companion

/**
 * Broad request intake for Capri's learning and self-development workflow.
 * Intake never filters a request by topic. This records intent and progress;
 * it does not itself access devices, accounts, networks, or install code.
 */
enum class CapriDevelopmentIntent {
    ASK, LEARN, RESEARCH, DESIGN, BUILD, ADD_CAPABILITY, EXECUTE_OWNER_DIRECTED
}

enum class CapriDevelopmentStage {
    RECEIVED, UNDERSTANDING, RESEARCHING, DESIGNING, BUILDING, TESTING,
    READY_FOR_OWNER_APPROVAL, OWNER_APPROVED, INSTALLED, ACTIVE, PAUSED, COMPLETE, FAILED
}

data class CapriDevelopmentRequest(
    val requestId: String,
    val originalRequest: String,
    val intent: CapriDevelopmentIntent,
    val stage: CapriDevelopmentStage = CapriDevelopmentStage.RECEIVED,
    val ownerApprovalRequired: Boolean = intent == CapriDevelopmentIntent.ADD_CAPABILITY ||
        intent == CapriDevelopmentIntent.EXECUTE_OWNER_DIRECTED,
    val ownerApproved: Boolean = false,
    val notes: String = ""
)

object CapriDevelopmentIntake {
    fun receive(requestId: String, request: String): CapriDevelopmentRequest? {
        val id = requestId.trim()
        val text = request.trim()
        if (!id.matches(Regex("[A-Za-z0-9_-]{1,80}")) || text.isBlank() || text.length > 12_000) return null
        return CapriDevelopmentRequest(id, text, inferIntent(text))
    }

    /** Topic-neutral intent recognition: every valid request is retained. */
    fun inferIntent(request: String): CapriDevelopmentIntent {
        val text = request.lowercase()
        return when {
            listOf("do this", "run this", "execute", "use the tool", "access my", "control my")
                .any(text::contains) -> CapriDevelopmentIntent.EXECUTE_OWNER_DIRECTED
            listOf("add this", "install", "add a tool", "add a capability", "integrate")
                .any(text::contains) -> CapriDevelopmentIntent.ADD_CAPABILITY
            listOf("build", "create a tool", "write code", "implement", "develop")
                .any(text::contains) -> CapriDevelopmentIntent.BUILD
            listOf("design", "architect", "plan a tool").any(text::contains) -> CapriDevelopmentIntent.DESIGN
            listOf("research", "investigate", "look into", "find out").any(text::contains) -> CapriDevelopmentIntent.RESEARCH
            listOf("learn", "study", "understand", "teach yourself").any(text::contains) -> CapriDevelopmentIntent.LEARN
            else -> CapriDevelopmentIntent.ASK
        }
    }

    /**
     * A model response is not proof that code was built or an action executed.
     * Informational work can finish; implementation/action requests remain
     * paused until the corresponding real capability and approval workflow exists.
     */
    fun outcomeStage(intent: CapriDevelopmentIntent): CapriDevelopmentStage =
        when (intent) {
            CapriDevelopmentIntent.ASK,
            CapriDevelopmentIntent.LEARN,
            CapriDevelopmentIntent.RESEARCH,
            CapriDevelopmentIntent.DESIGN -> CapriDevelopmentStage.COMPLETE
            CapriDevelopmentIntent.BUILD,
            CapriDevelopmentIntent.ADD_CAPABILITY,
            CapriDevelopmentIntent.EXECUTE_OWNER_DIRECTED -> CapriDevelopmentStage.PAUSED
        }

    fun advance(
        request: CapriDevelopmentRequest,
        next: CapriDevelopmentStage,
        explicitOwnerApproval: Boolean = false
    ): CapriDevelopmentRequest? {
        if (request.stage in setOf(CapriDevelopmentStage.COMPLETE, CapriDevelopmentStage.FAILED)) return null
        val approvalTransition = next in setOf(
            CapriDevelopmentStage.OWNER_APPROVED, CapriDevelopmentStage.INSTALLED, CapriDevelopmentStage.ACTIVE
        )
        if (approvalTransition && !explicitOwnerApproval && !request.ownerApproved) return null
        if (next == CapriDevelopmentStage.OWNER_APPROVED && !explicitOwnerApproval) return null
        return request.copy(
            stage = next,
            ownerApproved = request.ownerApproved ||
                (next == CapriDevelopmentStage.OWNER_APPROVED && explicitOwnerApproval)
        )
    }
}
