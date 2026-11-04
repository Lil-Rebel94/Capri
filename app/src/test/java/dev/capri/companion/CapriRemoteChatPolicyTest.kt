package dev.capri.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriRemoteChatPolicyTest {
    @Test
    fun remoteChatIsDeniedWithoutFreshExplicitConfirmation() {
        assertFalse(CapriRemoteChatPolicy.isAllowed(false))
    }

    @Test
    fun remoteChatIsAllowedOnlyWhenCurrentRequestIsConfirmed() {
        assertTrue(CapriRemoteChatPolicy.isAllowed(true))
    }

    @Test
    fun confirmationIsNotPersistedByThePolicy() {
        assertTrue(CapriRemoteChatPolicy.isAllowed(true))
        assertFalse(CapriRemoteChatPolicy.isAllowed(false))
    }
}
