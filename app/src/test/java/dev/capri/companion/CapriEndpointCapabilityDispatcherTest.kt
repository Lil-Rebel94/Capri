package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriEndpointCapabilityDispatcherTest {
    private fun pairedCore(peerId: String): CapriEndpointPairingCore {
        val core = CapriEndpointPairingCore()
        val challenge = core.createChallenge()
        val capabilities = setOf(
            CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO,
            CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS,
            CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY
        )
        val proof = CapriEndpointPairingCore.pairingTranscript(peerId, challenge.nonce, capabilities)
        val result = core.completePairing(
            challenge.challengeId,
            challenge.nonce,
            peerId,
            capabilities,
            proof
        ) { id, nonce, requested, supplied ->
            supplied.contentEquals(CapriEndpointPairingCore.pairingTranscript(id, nonce, requested))
        }
        assertEquals(CapriPairingStatus.PAIRED, result.status)
        return core
    }

    private fun snapshot() = CapriEndpointAgentCore.snapshot(
        endpointId = "endpoint_0001",
        displayName = "Capri Android",
        platform = "Android",
        platformVersion = "Android 15",
        agentVersion = "0.1.0",
        runtimeActive = true,
        capturedAtEpochMillis = 10_000L,
        resourceInventory = CapriEndpointResourceInventory(
            cpuCoreCount = 8,
            totalPhysicalMemoryBytes = 8_000_000_000L,
            availablePhysicalMemoryBytes = 4_000_000_000L,
            totalDataStorageBytes = 128_000_000_000L,
            availableDataStorageBytes = 64_000_000_000L,
            capturedAtEpochMillis = 10_000L
        )
    )

    @Test fun rejectsUnpairedPeerBeforeReturningAnyData() {
        val dispatcher = CapriEndpointCapabilityDispatcher(CapriEndpointPairingCore(), ::snapshot)
        val result = dispatcher.dispatch(
            "android-peer-1001",
            CapriEndpointRemoteRequest("request-0001", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        )
        assertEquals(CapriEndpointRemoteStatus.UNAUTHORIZED, result.status)
        assertNull(result.deviceInfo)
        assertNull(result.runtimeActive)
        assertNull(result.resourceInventory)
    }

    @Test fun returnsOnlyTheDataForTheAuthorizedCapability() {
        val peer = "android-peer-1002"
        val dispatcher = CapriEndpointCapabilityDispatcher(pairedCore(peer), ::snapshot)

        val info = dispatcher.dispatch(
            peer,
            CapriEndpointRemoteRequest("request-0002", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        )
        assertEquals(CapriEndpointRemoteStatus.OK, info.status)
        assertEquals("Capri Android", info.deviceInfo?.displayName)
        assertNull(info.runtimeActive)
        assertNull(info.resourceInventory)

        val runtime = dispatcher.dispatch(
            peer,
            CapriEndpointRemoteRequest("request-0003", CapriEndpointPairingCore.CAPABILITY_RUNTIME_STATUS)
        )
        assertEquals(true, runtime.runtimeActive)
        assertNull(runtime.deviceInfo)
        assertNull(runtime.resourceInventory)

        val resources = dispatcher.dispatch(
            peer,
            CapriEndpointRemoteRequest("request-0004", CapriEndpointPairingCore.CAPABILITY_RESOURCE_INVENTORY)
        )
        assertEquals(8, resources.resourceInventory?.cpuCoreCount)
        assertNull(resources.deviceInfo)
        assertNull(resources.runtimeActive)
    }

    @Test fun rejectsMalformedAndUnknownRequests() {
        val peer = "android-peer-1003"
        val dispatcher = CapriEndpointCapabilityDispatcher(pairedCore(peer), ::snapshot)
        assertEquals(
            CapriEndpointRemoteStatus.INVALID_REQUEST,
            dispatcher.dispatch(peer, CapriEndpointRemoteRequest("bad", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)).status
        )
        assertEquals(
            CapriEndpointRemoteStatus.UNSUPPORTED,
            dispatcher.dispatch(peer, CapriEndpointRemoteRequest("request-0005", "device.shell.execute")).status
        )
    }

    @Test fun revokedPeerImmediatelyLosesDispatchAccess() {
        val peer = "android-peer-1004"
        val core = pairedCore(peer)
        val dispatcher = CapriEndpointCapabilityDispatcher(core, ::snapshot)
        assertEquals(
            CapriEndpointRemoteStatus.OK,
            dispatcher.dispatch(peer, CapriEndpointRemoteRequest("request-0006", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)).status
        )
        assertEquals(1, core.revokePeer(peer))
        assertEquals(
            CapriEndpointRemoteStatus.UNAUTHORIZED,
            dispatcher.dispatch(peer, CapriEndpointRemoteRequest("request-0007", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)).status
        )
    }
}
