package dev.capri.companion

import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import java.util.concurrent.Executor

/**
 * Trusted owner-facing review surface. A strong biometric is requested only
 * after the owner explicitly approves the exact displayed request.
 * This screen does not itself dispatch a device operation.
 */
class CapriApprovalActivity : FragmentActivity() {
    private lateinit var store: CapriOwnerApprovalStore
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private val biometricSigner = CapriBiometricActionSigner()
    private val mainExecutor = Executor { command -> runOnUiThread(command) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = CapriOwnerApprovalStore(this)
        val padding = (20 * resources.displayMetrics.density).toInt()
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        status = TextView(this).apply {
            textSize = 15f
            setPadding(0, 0, 0, padding)
        }
        content.addView(TextView(this).apply {
            text = "OWNER APPROVALS"
            textSize = 24f
            setPadding(0, 0, 0, padding)
        })
        content.addView(status)
        val scroll = ScrollView(this).apply { addView(content) }
        setContentView(scroll)
        renderRequests()
    }

    private fun renderRequests() {
        while (content.childCount > 2) content.removeViewAt(2)
        val records = store.list().filter {
            it.state == CapriOwnerApprovalState.AWAITING_OWNER_DECISION ||
                it.state == CapriOwnerApprovalState.DEFERRED || it.state == CapriOwnerApprovalState.AUTHENTICATION_FAILED
        }
        status.text = if (records.isEmpty()) {
            "No requests are waiting for your decision."
        } else {
            "${records.size} request(s) need review. Each approval applies only to the exact scope shown."
        }
        records.forEach { record ->
            val request = record.request
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, (24 * resources.displayMetrics.density).toInt())
            }
            panel.addView(TextView(this).apply {
                text = "${request.operation} — ${request.resource}\n\nWhy: ${request.rationale}\n\nExact scope: ${request.scope}\n\nRisk: ${request.riskSummary}\n\nStatus: ${record.state}"
                textSize = 16f
            })
            if (request.detailText.isNotEmpty()) {
                panel.addView(TextView(this).apply {
                    text = "\\nCOMPLETE REVIEW DETAIL\\n\\n" + request.detailText
                    textSize = 14f
                    setTextIsSelectable(true)
                })
            }
            if (request.contentHash.isNotEmpty()) {
                panel.addView(TextView(this).apply {
                    text = "\\nProposal SHA-256: " + request.contentHash
                    textSize = 12f
                    setTextIsSelectable(true)
                })
            }
            if (record.state == CapriOwnerApprovalState.AUTHENTICATION_FAILED) {
                panel.addView(Button(this).apply {
                    text = "Return to owner decision"
                    setOnClickListener {
                        if (store.retryAfterAuthenticationFailure(request.requestId)) renderRequests()
                        else status.text = "Could not reopen the request."
                    }
                }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            } else if (record.state == CapriOwnerApprovalState.DEFERRED) {
                panel.addView(Button(this).apply {
                    text = "Review this request"
                    setOnClickListener {
                        if (store.reopenDeferred(request.requestId, System.currentTimeMillis())) renderRequests()
                        else status.text = "The request could not be reopened. Stored data was preserved."
                    }
                }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            } else {
                panel.addView(Button(this).apply {
                    text = "Approve and authenticate"
                    setOnClickListener { approveWithBiometric(request.requestId) }
                }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                panel.addView(Button(this).apply {
                    text = "Decline"
                    setOnClickListener {
                        if (store.decide(request.requestId, CapriOwnerDecision.DECLINE, System.currentTimeMillis())) {
                            status.text = "Request declined. No operation was run."
                            renderRequests()
                        } else status.text = "The decline could not be saved. No operation was run."
                    }
                }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                panel.addView(Button(this).apply {
                    text = "Later"
                    setOnClickListener {
                        if (store.decide(request.requestId, CapriOwnerDecision.DEFER, System.currentTimeMillis())) {
                            status.text = "Saved for later. This is not approval."
                            renderRequests()
                        } else status.text = "The deferral could not be saved."
                    }
                }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            content.addView(panel)
        }
    }

    private fun approveWithBiometric(requestId: String) {
        if (!store.decide(requestId, CapriOwnerDecision.APPROVE, System.currentTimeMillis())) {
            status.text = "Approval could not be saved. No operation was run."
            return
        }
        val availability = BiometricManager.from(this).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        )
        if (availability != BiometricManager.BIOMETRIC_SUCCESS) {
            store.biometricResult(requestId, false)
            renderRequests()
            status.text = when (availability) {
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "Strong biometric hardware is unavailable. Nothing was executed."
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "Biometric hardware is temporarily unavailable. Nothing was executed."
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "No strong biometric is enrolled. Enroll one in Android settings; Capri will not use a PIN fallback."
                else -> "Strong biometric authentication is unavailable. Nothing was executed."
            }
            return
        }

        val request = store.list().firstOrNull { it.request.requestId == requestId }?.request
        if (request == null) {
            store.biometricResult(requestId, false)
            renderRequests()
            status.text = "The approval request is no longer available. No operation was authorized."
            return
        }
        val pendingSignature = runCatching { biometricSigner.prepare(request) }.getOrElse {
            store.biometricResult(requestId, false)
            renderRequests()
            status.text = "A per-request Keystore signing key could not be prepared. No operation was authorized."
            return
        }

        val prompt = BiometricPrompt(this, mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    val proofCreated = biometricSigner.finish(
                        pendingSignature, result.cryptoObject?.signature
                    )
                    val saved = proofCreated &&
                        store.biometricResult(requestId, true)
                    if (!proofCreated) {
                        biometricSigner.discard(requestId)
                        store.biometricResult(requestId, false)
                    }
                    renderRequests()
                    status.text = if (saved) {
                        "Strong biometric verified and a request-bound Keystore proof was created. The execution broker must consume that proof before any handler can run."
                    } else {
                        "Authentication did not produce a valid request-bound proof. No operation was authorized."
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    biometricSigner.discard(requestId)
                    store.biometricResult(requestId, false)
                    renderRequests()
                    status.text = "Authentication ended without approval: ${errString}. No operation was run."
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    status.text = "Biometric not recognized. Try again or cancel; no operation has run."
                }
            })
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Authorize Capri action")
            .setSubtitle("Authenticate to approve this exact request")
            .setDescription("No PIN, password, or device-credential fallback is enabled.")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Cancel")
            .build()
        prompt.authenticate(promptInfo, biometricSigner.cryptoObject(pendingSignature))
    }
}
