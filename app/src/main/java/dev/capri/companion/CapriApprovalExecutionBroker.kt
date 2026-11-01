package dev.capri.companion

import android.os.SystemClock

/**
 * One-time handoff from owner approval to a registered operation handler.
 *
 * The request is durably consumed before handler invocation. Handlers must use
 * requestId as an idempotency key for any remote or multi-step side effect.
 * A crash after consumption can leave an operation incomplete, but cannot
 * silently make the same biometric approval reusable.
 */
class CapriApprovalExecutionBroker(
    private val store: CapriOwnerApprovalStore
) {
    fun execute(
        requestId: String,
        expectedResource: String,
        expectedOperation: CapriOwnerOperation,
        expectedScope: String,
        nowEpochMillis: Long,
        handler: (request: CapriOwnerApprovalRequest, idempotencyKey: String) -> Boolean
    ): CapriExecutionResult {
        if (expectedResource.isBlank() || expectedScope.isBlank() || nowEpochMillis < 0) {
            return CapriExecutionResult.REJECTED
        }

        val request = store.list().firstOrNull { it.request.requestId == requestId }?.request
            ?: return CapriExecutionResult.REJECTED
        if (request.resource != expectedResource ||
            request.operation != expectedOperation ||
            request.scope != expectedScope
        ) return CapriExecutionResult.REJECTED

        // Timestamp state alone is not proof of biometric authorization.
        // Consume the cryptographic proof first; if the trusted UI has not
        // issued one, fail closed and never invoke the handler.
        if (!CapriBiometricProofVault.consume(request, SystemClock.elapsedRealtime())) {
            return CapriExecutionResult.REJECTED
        }

        val consumed = store.beginExecution(requestId, nowEpochMillis)
            ?: return CapriExecutionResult.REJECTED
        if (consumed != request) return CapriExecutionResult.REJECTED

        return try {
            if (handler(consumed, requestId)) {
                if (store.markExecuted(requestId)) CapriExecutionResult.SUCCEEDED
                else CapriExecutionResult.HANDLER_SUCCEEDED_AUDIT_SAVE_FAILED
            } else {
                CapriExecutionResult.HANDLER_FAILED_AFTER_CONSUMPTION
            }
        } catch (_: Exception) {
            CapriExecutionResult.HANDLER_FAILED_AFTER_CONSUMPTION
        }
    }
}

enum class CapriExecutionResult {
    REJECTED,
    SUCCEEDED,
    HANDLER_FAILED_AFTER_CONSUMPTION,
    HANDLER_SUCCEEDED_AUDIT_SAVE_FAILED
}
