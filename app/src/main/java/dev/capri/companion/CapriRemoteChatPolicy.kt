package dev.capri.companion

/**
 * Remote chat is a distinct privacy boundary. It is permitted only after a
 * fresh, explicit owner confirmation for the current request. This policy
 * deliberately has no remembered/default consent state.
 */
internal object CapriRemoteChatPolicy {
    fun isAllowed(publicContextConfirmedForThisRequest: Boolean): Boolean =
        publicContextConfirmedForThisRequest
}
