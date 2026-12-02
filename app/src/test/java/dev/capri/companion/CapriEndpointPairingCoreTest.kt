package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriEndpointPairingCoreTest {
    private class MutableClock(var now: Long = 10_000L) {
        fun read(): Long = now
    }

    private val validProof: (String, String, Set<String>, ByteArray) -> Boolean =
        { peer, nonce, capabilities, proof ->
            proof.contentEquals(CapriEndpointPairingCore.pairingTranscript(peer, nonce, capabilities))
        }

    private fun proof(peer: String, nonce: String, capabilities: Set<String>) =
        CapriEndpointPairingCore.pairingTranscript(peer, nonce, capabilities)

    @Test fun pairsPeerWithOnlyRecognizedRequestedCapabilities() {
        val core = CapriEndpointPairingCore()
        val challenge = core.createChallenge()
        val peer = "android-peer-0001"
        val requested = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO, "device.shell.execute")
        val result = core.completePairing(
            challenge.challengeId, challenge.nonce, peer, requested,
            proof(peer, challenge.nonce, requested), validProof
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
        val requested = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        val signed = proof(peer, challenge.nonce, requested)
        assertEquals(
            CapriPairingStatus.PAIRED,
            core.completePairing(challenge.challengeId, challenge.nonce, peer, requested, signed, validProof).status
        )
        assertEquals(
            CapriPairingStatus.INVALID_CHALLENGE,
            core.completePairing(challenge.challengeId, challenge.nonce, peer, requested, signed, validProof).status
        )
    }

    @Test fun failedProofConsumesChallenge() {
        val core = CapriEndpointPairingCore()
        val challenge = core.createChallenge()
        val peer = "android-peer-0003"
        val requested = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        val failed = core.completePairing(
            challenge.challengeId, challenge.nonce, peer, requested,
            byteArrayOf(1), { _, _, _, _ -> false }
        )
        assertEquals(CapriPairingStatus.INVALID_PROOF, failed.status)
        assertEquals(
            CapriPairingStatus.INVALID_CHALLENGE,
            core.completePairing(
                challenge.challengeId, challenge.nonce, peer, requested,
                proof(peer, challenge.nonce, requested), validProof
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
        val deviceInfo = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        assertEquals(
            CapriPairingStatus.EXPIRED,
            core.completePairing(
                expiredChallenge.challengeId, expiredChallenge.nonce, "android-peer-0004",
                deviceInfo, byteArrayOf(1), { _, _, _, _ -> true }
            ).status
        )

        val liveChallenge = core.createChallenge()
        val peer = "android-peer-0005"
        val runtime = setOf(CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS)
        val paired = core.completePairing(
            liveChallenge.challengeId, liveChallenge.nonce, peer, runtime,
            proof(peer, liveChallenge.nonce, runtime), validProof
        ).grant!!
        clock.now += 2_000
        assertFalse(core.isAuthorized(paired.grantId, peer, CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS))
        assertEquals(0, core.activeGrantCount())
    }

    @Test fun supportsGrantAndPeerRevocation() {
        val core = CapriEndpointPairingCore()
        fun pair(peer: String): CapriPairedDeviceGrant {
            val challenge = core.createChallenge()
            val requested = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
            return core.completePairing(
                challenge.challengeId, challenge.nonce, peer, requested,
                proof(peer, challenge.nonce, requested), validProof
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
        val requested = setOf("device.shell.execute")
        val result = core.completePairing(
            challenge.challengeId, challenge.nonce, peer, requested,
            proof(peer, challenge.nonce, requested), validProof
        )
        assertEquals(CapriPairingStatus.NO_VALID_CAPABILITIES, result.status)
        assertEquals(0, core.activeGrantCount())
    }

    @Test fun rejectsOversizedCapabilityRequestsBeforeProofVerification() {
        val core = CapriEndpointPairingCore()
        val challenge = core.createChallenge()
        val peer = "android-peer-0010"
        val oversized = (1..33).map { "capability.$it" }.toSet()
        val result = core.completePairing(
            challenge.challengeId, challenge.nonce, peer, oversized,
            byteArrayOf(1), { _, _, _, _ -> fail("Verifier must not run for malformed requests"); false }
        )
        assertEquals(CapriPairingStatus.INVALID_REQUEST, result.status)
        assertEquals(0, core.activeGrantCount())
    }

    @Test fun restoresPersistedGrantsWhenCoreIsRecreated() {
        class MemoryStore : CapriEndpointGrantPersistence {
            var saved: List<CapriPairedDeviceGrant> = emptyList()
            override fun load() = saved
            override fun save(grants: List<CapriPairedDeviceGrant>) { saved = grants.toList() }
        }
        val store = MemoryStore()
        val firstCore = CapriEndpointPairingCore(grantStore = store)
        val challenge = firstCore.createChallenge()
        val peer = "android-peer-0011"
        val requested = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        val grant = firstCore.completePairing(
            challenge.challengeId, challenge.nonce, peer, requested,
            CapriEndpointPairingCore.pairingTranscript(peer, challenge.nonce, requested),
            { id, nonce, capabilities, proof ->
                proof.contentEquals(CapriEndpointPairingCore.pairingTranscript(id, nonce, capabilities))
            }
        ).grant!!
        val recreatedCore = CapriEndpointPairingCore(grantStore = store)
        assertTrue(recreatedCore.isAuthorized(grant.grantId, peer, CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO))
    }

    @Test fun failedGrantPersistenceDoesNotCreateAnInMemoryGrant() {
        val failingStore = object : CapriEndpointGrantPersistence {
            override fun load() = emptyList<CapriPairedDeviceGrant>()
            override fun save(grants: List<CapriPairedDeviceGrant>) {
                throw IllegalStateException("simulated storage failure")
            }
        }
        val core = CapriEndpointPairingCore(grantStore = failingStore)
        val challenge = core.createChallenge()
        val peer = "android-peer-0012"
        val requested = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        try {
            core.completePairing(
                challenge.challengeId, challenge.nonce, peer, requested,
                CapriEndpointPairingCore.pairingTranscript(peer, challenge.nonce, requested),
                { id, nonce, capabilities, proof ->
                    proof.contentEquals(CapriEndpointPairingCore.pairingTranscript(id, nonce, capabilities))
                }
            )
            fail("Pairing must fail when grant persistence fails")
        } catch (_: IllegalStateException) {
            assertEquals(0, core.activeGrantCount())
        }
    }

    @Test fun expiredPersistedGrantsArePrunedOnStartup() {
        class MemoryStore : CapriEndpointGrantPersistence {
            var saved: List<CapriPairedDeviceGrant> = listOf(
                CapriPairedDeviceGrant(
                    "expired-grant", "android-peer-0013",
                    setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO),
                    1_000L, 2_000L
                )
            )
            override fun load() = saved
            override fun save(grants: List<CapriPairedDeviceGrant>) { saved = grants.toList() }
        }
        val clock = MutableClock(2_000L)
        val store = MemoryStore()
        val core = CapriEndpointPairingCore(clock = clock::read, grantStore = store)
        assertEquals(0, core.activeGrantCount())
        assertTrue(store.saved.isEmpty())
    }

    @Test fun revocationIsPersistedBeforeGrantIsRemoved() {
        class MemoryStore : CapriEndpointGrantPersistence {
            var saved: List<CapriPairedDeviceGrant> = emptyList()
            override fun load() = saved
            override fun save(grants: List<CapriPairedDeviceGrant>) { saved = grants.toList() }
        }
        val store = MemoryStore()
        val core = CapriEndpointPairingCore(grantStore = store)
        val challenge = core.createChallenge()
        val peer = "android-peer-0014"
        val requested = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        val grant = core.completePairing(
            challenge.challengeId, challenge.nonce, peer, requested,
            proof(peer, challenge.nonce, requested), validProof
        ).grant!!
        assertEquals(1, store.saved.size)
        assertTrue(core.revokeGrant(grant.grantId))
        assertTrue(store.saved.isEmpty())
        assertFalse(core.isAuthorized(grant.grantId, peer, CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO))
    }


    @Test fun grantsOnlyCapabilitiesAvailableOnThisEndpoint() {
        val core = CapriEndpointPairingCore(
            allowedCapabilities = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        )
        val challenge = core.createChallenge()
        val peer = "android-peer-0015"
        val requested = setOf(
            CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO,
            CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS
        )
        val result = core.completePairing(
            challenge.challengeId, challenge.nonce, peer, requested,
            proof(peer, challenge.nonce, requested), validProof
        )
        val grant = result.grant!!
        assertEquals(setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO), grant.capabilities)
        assertFalse(core.isAuthorized(
            grant.grantId, peer, CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS
        ))
    }

    @Test fun pairingTranscriptIsStableAndCapabilityOrderIndependent() {
        val first = CapriEndpointPairingCore.pairingTranscript(
            "android-peer-0009", "nonce-value",
            setOf("runtime.status.read", "device.info.read")
        )
        val second = CapriEndpointPairingCore.pairingTranscript(
            "android-peer-0009", "nonce-value",
            linkedSetOf("device.info.read", "runtime.status.read")
        )
        assertArrayEquals(first, second)
        assertFalse(first.contentEquals(CapriEndpointPairingCore.pairingTranscript(
            "android-peer-0009", "different-nonce",
            setOf("runtime.status.read", "device.info.read")
        )))
    }
}
