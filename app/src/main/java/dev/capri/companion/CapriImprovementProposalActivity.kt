package dev.capri.companion

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/**
 * Read-only cloud proposal browser. The only local action creates a review
 * request; this screen cannot approve, apply, or modify a proposal.
 */
class CapriImprovementProposalActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var content: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (18 * resources.displayMetrics.density).toInt()
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        content.addView(TextView(this).apply {
            text = "CAPRI IMPROVEMENT PROPOSALS"
            textSize = 21f
        })
        status = TextView(this).apply {
            text = "Only saved, integrity-verified proposals are shown. Nothing here applies code."
            textSize = 14f
            setPadding(0, padding / 2, 0, padding)
        }
        content.addView(status)
        content.addView(Button(this).apply {
            text = "Refresh proposals"
            setOnClickListener { loadProposals() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        setContentView(ScrollView(this).apply { addView(content) })
        loadProposals()
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun loadProposals() {
        val saved = CapriGatewayCredentials.readSaved(this)
        if (saved == null) {
            status.text = "No encrypted, remembered gateway token is available. Save one in the Brain Gateway settings to read proposals."
            return
        }
        status.text = "Loading proposals…"
        io.execute {
            val result = CapriImprovementProposalClient.list(saved.endpoint, saved.token)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                while (content.childCount > 3) content.removeViewAt(3)
                result.onSuccess { proposals ->
                    status.text = if (proposals.isEmpty()) "No saved proposals." else
                        proposals.size.toString() + " proposal(s). Select one to inspect the complete record."
                    proposals.forEach { proposal ->
                        content.addView(Button(this).apply {
                            text = proposal.title + "\n" + proposal.status + " · " + proposal.contentHash.take(12) + "…"
                            setOnClickListener { loadProposal(proposal.proposalId) }
                        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    }
                }.onFailure {
                    status.text = "Could not load proposals: " + (it.message ?: "gateway error")
                }
            }
        }
    }

    private fun loadProposal(proposalId: String) {
        val saved = CapriGatewayCredentials.readSaved(this) ?: run {
            status.text = "Saved gateway credentials are unavailable."
            return
        }
        status.text = "Loading complete proposal…"
        io.execute {
            val result = CapriImprovementProposalClient.read(saved.endpoint, saved.token, proposalId)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { proposal -> renderProposal(proposal) }
                    .onFailure { status.text = "Could not read proposal: " + (it.message ?: "gateway error") }
            }
        }
    }

    private fun renderProposal(proposal: CapriImprovementProposal) {
        while (content.childCount > 3) content.removeViewAt(3)
        status.text = "Gateway and on-device SHA-256 checks passed. Approval: not granted. Execution: unavailable."
        val details = buildString {
            append("TITLE\n").append(proposal.title)
            append("\n\nSUMMARY\n").append(proposal.summary)
            append("\n\nRATIONALE\n").append(proposal.rationale)
            append("\n\nAFFECTED FILES\n").append(proposal.affectedFiles.joinToString("\n"))
            append("\n\nRISK\n").append(proposal.risk)
            append("\n\nROLLBACK\n").append(proposal.rollback)
            append("\n\nEVIDENCE (UNVERIFIED REFERENCES)\n")
            append(if (proposal.evidence.isEmpty()) "None" else proposal.evidence.joinToString("\n"))
            append("\n\nCOMPLETE PATCH\n").append(proposal.patch)
            append("\n\nSHA-256\n").append(proposal.contentHash)
        }
        content.addView(TextView(this).apply {
            text = details
            textSize = 13f
            setTextIsSelectable(true)
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        if (proposal.status == "pending_owner_review") {
            content.addView(Button(this).apply {
                text = "Prepare owner review"
                setOnClickListener { prepareOwnerReview(proposal) }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        } else {
            content.addView(TextView(this).apply {
                text = "This proposal is no longer pending and cannot be added to a new approval request."
            })
        }
    }

    private fun prepareOwnerReview(proposal: CapriImprovementProposal) {
        val detail = buildString {
            append("REVIEW ONLY: biometric authentication signs this exact review packet. It does not apply the patch or approve it on the gateway.\n\n")
            append("PROPOSAL TITLE\n").append(proposal.title)
            append("\n\nSUMMARY\n").append(proposal.summary)
            append("\n\nCOMPLETE RATIONALE\n").append(proposal.rationale)
            append("\n\nCOMPLETE RISK ANALYSIS\n").append(proposal.risk)
            append("\n\nCOMPLETE PATCH\n").append(proposal.patch)
            append("\n\nAFFECTED FILES\n").append(proposal.affectedFiles.joinToString("\n"))
            append("\n\nEVIDENCE (UNVERIFIED)\n")
            append(if (proposal.evidence.isEmpty()) "None" else proposal.evidence.joinToString("\n"))
            append("\n\nROLLBACK PLAN\n").append(proposal.rollback)
        }
        if (detail.length > 40_000) {
            status.text = "The complete review packet exceeds the Android approval detail limit. Nothing was queued."
            return
        }
        val request = CapriOwnerApprovalRequest(
            requestId = "proposal_" + proposal.proposalId.replace("-", ""),
            resource = "Capri improvement proposal " + proposal.proposalId,
            operation = CapriOwnerOperation.MODIFY,
            rationale = proposal.rationale.take(1000),
            scope = ("Review exact proposal SHA-256 " + proposal.contentHash + "; files: " +
                proposal.affectedFiles.joinToString(", ")).take(1000),
            riskSummary = proposal.risk.take(1000),
            createdAtEpochMillis = System.currentTimeMillis(),
            detailText = detail,
            contentHash = proposal.contentHash
        )
        if (!CapriOwnerApprovalStore(this).create(request)) {
            status.text = "Could not save the owner-review request. No approval was granted."
            return
        }
        startActivity(Intent(this, CapriApprovalActivity::class.java))
    }
}
