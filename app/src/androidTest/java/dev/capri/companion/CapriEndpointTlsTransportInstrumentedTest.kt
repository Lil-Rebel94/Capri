package dev.capri.companion

import android.test.AndroidTestCase
import java.util.UUID

/** Runs mutual-TLS loopback against the real Android Keystore provider. */
class CapriEndpointTlsTransportInstrumentedTest : AndroidTestCase() {
    fun testPinnedMutualTlsDispatchesOnlyGrantedCapability() {
        val identity = CapriAndroidDeviceIdentity("capri.test.transport.${UUID.randomUUID()}")
        val pairing = CapriEndpointPairingCore(
            allowedCapabilities = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        )
        val publicIdentity = identity.publicIdentity()
        val challenge = pairing.createChallenge()
        val capabilities = setOf(CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
        val proof = identity.signPairingRequest(publicIdentity.peerId, challenge.nonce, capabilities)
        val paired = pairing.completePairing(
            challenge.challengeId,
            challenge.nonce,
            publicIdentity.peerId,
            capabilities,
            proof
        ) { peerId, nonce, requested, signature ->
            CapriPairingProof.verify(
                java.util.Base64.getDecoder().decode(publicIdentity.publicKeyBase64),
                peerId,
                nonce,
                requested,
                signature
            )
        }
        assertEquals(CapriPairingStatus.PAIRED, paired.status)

        val snapshot = CapriEndpointAgentCore.snapshot(
            endpointId = "endpoint_0001",
            displayName = "Loopback Capri",
            platform = "Android",
            platformVersion = "instrumented",
            agentVersion = "test",
            runtimeActive = true,
            capturedAtEpochMillis = System.currentTimeMillis()
        )
        val dispatcher = CapriEndpointCapabilityDispatcher(pairing) { snapshot }
        val transport = CapriEndpointTlsTransport(identity, pairing, dispatcher)
        try {
            val port = transport.startServer()
            val response = transport.request(
                "127.0.0.1",
                port,
                publicIdentity.peerId,
                CapriEndpointRemoteRequest(
                    "tls-test-0001",
                    CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO
                )
            )
            assertEquals(CapriEndpointRemoteStatus.OK, response.status)
            assertEquals("Loopback Capri", response.deviceInfo?.displayName)
            assertNull(response.runtimeActive)

            val wrongFingerprint = "sha256:" + "0".repeat(64)
            assertFalse(runCatching {
                transport.request(
                    "127.0.0.1", port, wrongFingerprint,
                    CapriEndpointRemoteRequest("tls-test-0002", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
                )
            }.isSuccess)

            pairing.revokePeer(publicIdentity.peerId)
            assertFalse(runCatching {
                transport.request(
                    "127.0.0.1", port, publicIdentity.peerId,
                    CapriEndpointRemoteRequest("tls-test-0003", CapriEndpointPairingCore.CAPABILITY_DEVICE_INFO)
                )
            }.isSuccess)
        } finally {
            transport.close()
            identity.deleteIdentity()
        }
    }
}
