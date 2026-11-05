package dev.capri.companion

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriToolManifestTest {
    private fun manifest(
        capabilities: Set<String> = setOf("files.read"),
        network: Boolean = false,
        risk: ToolRisk = ToolRisk.READ_ONLY
    ) = CapriToolManifest(
        id = "project_reader",
        version = 1,
        displayName = "Project reader",
        description = "Reads selected project files and summarizes them.",
        entryPoint = "capri.tools.ProjectReader",
        requestedCapabilities = capabilities,
        risk = risk,
        networkRequired = network,
        artifactSha256 = "a".repeat(64)
    )

    @Test fun validManifestRoundTripsAndSortsCapabilities() {
        val original = manifest(setOf("files.read", "network.fetch"), network = true)
        assertTrue(original.validate().isEmpty())
        val encoded = original.toJson().toString()
        val restored = CapriToolManifest.fromJson(JSONObject(encoded))
        assertEquals(original, restored)
        assertEquals("files.read", restored.toJson().getJSONArray("requested_capabilities").getString(0))
    }

    @Test fun networkNeedsExplicitCapability() {
        assertTrue(manifest(network = true).validate().any { it.contains("explicit network capability") })
    }

    @Test fun invalidHashAndPrivilegedToolAreRejected() {
        assertTrue(manifest().copy(artifactSha256 = "not-a-hash").validate().any { it.contains("SHA-256") })
        assertTrue(manifest(risk = ToolRisk.PRIVILEGED_OR_DESTRUCTIVE).validate()
            .any { it.contains("cannot be installed") })
    }

    @Test fun unknownSchemaIsRejected() {
        val json = manifest().toJson().put("schema_version", 999)
        assertTrue(runCatching { CapriToolManifest.fromJson(json) }.isFailure)
    }

    @Test fun duplicateCapabilitiesAreRejectedRatherThanSilentlyCollapsed() {
        val json = manifest().toJson()
        json.getJSONArray("requested_capabilities").put("files.read")
        val result = runCatching { CapriToolManifest.fromJson(json) }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("Duplicate capability"))
    }
}
