package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriEndpointPairingCoreTest {
    private class MutableClock(var now: Long = 10_000L) {
        fun read(): Long = now
    }

    private val validProof: (String, String, Set<String>, ByteArray) -> Boolean =
        { peer, nonce, capabilities, proof -> proof.contentEquals("$peer:$nonce:${capabilities.sorted().joinToString(",")}".toByteArray()) }

    @Test fun pairsPeerWithOnlyRecognizedRequestedCapabilities() {
        val clock = MutableClock()
        val core = CapriEndpointPairingCore(clock = clock::read)
        val challenge = core.createChallenge()
        val peer = "android-peer-0001"
        val requested = setOf(
            CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO,
            "device.shell.execute"
        )
        val result = core.completePairing(
            challenge.challengeId, challenge.nonce, peer, requested,
            "$peer:${challenge.nonce}:${requested.sorted().joinToString(",")}".toByteArray(), validProof
        )
        assertEquals(CapriPairingStatus.PAIRED, result.status)
        val grant = result.grant!!
        assertEquals(setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO), grant.capabilities)
        assertTrue(core.isAuthorized(grant.grantId, peer, CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO))
        assertFalse(core.isAuthorized(grant.grantId, peer, "device.shell.execute"))
        assertFalse(core.isAuthorized(grant.grantId, "different-peer", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO))
    }

    @Test fun challengeCannotBeReplayedEvenAfterSuccessfulPairing() {
        val core = CapriEndpointPairingCore()
        val challenge = core.createChallenge()
        val peer = "android-peer-0002"
        val proof = "$peer:${challenge.nonce}:${setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO).sorted().joinToString(",")}".toByteArray()
        assertEquals(
            CapriPairingStatus.PAIRED,
            core.completePairing(
                challenge.challengeId, challenge.nonce, peer,
                setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO), proof, validProof
            ).status
        )
        assertEquals(
            CapriPairingStatus.INVALID_CHALLENGE,
            core.completePairing(
                challenge.challengeId, challenge.nonce, peer,
                setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO), proof, validProof
            ).status
        )
    }

    @Test fun failedProofConsumesChallenge() {
        val core = CapriEndpointPairingCore()
        val challenge = core.createChallenge()
        val peer = "android-peer-0003"
        val failed = core.completePairing(
            challenge.challengeId, challenge.nonce, peer,
            setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO),
            byteArrayOf(1), { _, _, _, _ -> false }
        )
        assertEquals(CapriPairingStatus.INVALID_PROOF, failed.status)
        assertEquals(
            CapriPairingStatus.INVALID_CHALLENGE,
            core.completePairing(
                challenge.challengeId, challenge.nonce, peer,
                setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO),
                "$peer:${challenge.nonce}:${setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO).sorted().joinToString(",")}".toByteArray(), validProof
            ).status
        )
        assertEquals(0, core.activeGrantCount())
    }

    @Test fun expiresChallengesAndGrants() {
        val clock = MutableClock()
        val core = CapriEndpointPairingCore(
            clock = clock::read,
            challengeLifetimeMillis = 1_000,
            grantLifetimeMillis = 2_000
        )
        val expiredChallenge = core.createChallenge()
        clock.now += 1_000
        assertEquals(
            CapriPairingStatus.EXPIRED,
            core.completePairing(
                expiredChallenge.challengeId, expiredChallenge.nonce, "android-peer-0004",
                setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO),
                byteArrayOf(1), { _, _, _, _ -> true }
            ).status
        )

        val liveChallenge = core.createChallenge()
        val peer = "android-peer-0005"
        val paired = core.completePairing(
            liveChallenge.challengeId, liveChallenge.nonce, peer,
            setOf(CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS),
            "$peer:${liveChallenge.nonce}:${setOf(CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS).sorted().joinToString(",")}".toByteArray(), validProof
        ).grant!!
        clock.now += 2_000
        assertFalse(core.isAuthorized(paired.grantId, peer, CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS))
        assertEquals(0, core.activeGrantCount())
    }

    @Test fun supportsGrantAndPeerRevocation() {
        val core = CapriEndpointPairingCore()
        fun pair(peer: String): CapriCapabilityGrant {
            val challenge = core.createChallenge()
            return core.completePairing(
                challenge.challengeId, challenge.nonce, peer,
                setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO),
                "$peer:${challenge.nonce}:${setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO).sorted().joinToString(",")}".toByteArray(), validProof
            ).grant!!
        }
        val first = pair("android-peer-0006")
        val second = pair("android-peer-0007")
        assertTrue(core.revokeGrant(first.grantId))
        assertFalse(core.isAuthorized(first.grantId, first.peerId, CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO))
        assertEquals(1, core.revokePeer(second.peerId))
        assertEquals(0, core.activeGrantCount())
    }

    @Test fun rejectsPairingWithoutAnAllowedCapability() {
        val core = CapriEndpointPairingCore()
        val challenge = core.createChallenge()
        val peer = "android-peer-0008"
        val result = core.completePairing(
            challenge.challengeId, challenge.nonce, peer, setOf("device.shell.execute"),
            "$peer:${challenge.nonce}:device.shell.execute".toByteArray(), validProof
        )
        assertEquals(CapriPairingStatus.NO_VALID_CAPABILITIES, result.status)
        assertEquals(0, core.activeGrantCount())
    }
}
