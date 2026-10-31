package dev.capri.companion

data class CapriWorkPlan(
    val objective: String,
    val category: String,
    val steps: List<String>,
    val completionEvidence: List<String>
)

/**
 * First local planning capability. Produces an inspectable plan; it does not
 * pretend that planning alone has performed research, modified files, or tested code.
 */
class CapriObjectivePlanner {
    fun plan(objective: String): CapriWorkPlan {
        require(objective.isNotBlank())
        val text = objective.trim()
        val normalized = text.lowercase()
        val category = when {
            listOf("code", "build", "implement", "software", "app", "program").any(normalized::contains) ->
                "software_engineering"
            listOf("research", "compare", "investigate", "find out", "study").any(normalized::contains) ->
                "research"
            listOf("device", "usb", "bluetooth", "network", "tv", "phone").any(normalized::contains) ->
                "device_capability"
            else -> "general"
        }
        val steps = when (category) {
            "software_engineering" -> listOf(
                "Inspect the relevant project files and existing implementation.",
                "Identify the smallest concrete change that advances the objective.",
                "Implement the change without replacing unrelated working features.",
                "Run available checks and record exact commands and results.",
                "Review failures, correct defects, and preserve a reproducible checkpoint."
            )
            "research" -> listOf(
                "Translate the objective into specific questions that need evidence.",
                "Identify authoritative and independent sources for each question.",
                "Collect dated findings and preserve source references.",
                "Separate verified facts, conflicting evidence, and unresolved questions.",
                "Produce a concise conclusion with evidence and remaining uncertainties."
            )
            "device_capability" -> listOf(
                "Identify the exact device and currently observable interfaces.",
                "Inventory supported, documented protocols and available adapters.",
                "Check existing target-specific authorization before any interaction.",
                "Use only documented operations within the approved capability and scope.",
                "Record results, limitations, and evidence-backed next steps."
            )
            else -> listOf(
                "Clarify the desired outcome and measurable definition of done.",
                "Break the objective into small, independently verifiable steps.",
                "Identify required information, tools, and dependencies.",
                "Complete each permitted step and preserve progress checkpoints.",
                "Compare the result with the definition of done and record remaining work."
            )
        }
        return CapriWorkPlan(
            objective = text,
            category = category,
            steps = steps,
            completionEvidence = listOf(
                "A saved result addresses the stated objective.",
                "Each factual claim is traceable to evidence or marked unresolved.",
                "Any implementation has recorded verification results.",
                "Unfinished work and blockers are preserved for resumption."
            )
        )
    }

    fun render(plan: CapriWorkPlan): String = buildString {
        appendLine("PLAN CATEGORY: ${plan.category}")
        appendLine("OBJECTIVE: ${plan.objective}")
        appendLine("STEPS:")
        plan.steps.forEachIndexed { index, step -> appendLine("${index + 1}. $step") }
        appendLine("DEFINITION OF DONE:")
        plan.completionEvidence.forEach { appendLine("- $it") }
        append("STATUS: Plan created; execution has not yet been performed.")
    }
}
