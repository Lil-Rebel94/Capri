package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriToolboxTest {
    @Test fun toolboxHasUniqueStableIds() {
        val ids = CapriToolbox.tools.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.isNotBlank() })
    }

    @Test fun toolboxDoesNotClaimProtectedFeaturesAreAlreadyImplemented() {
        assertEquals(CapriToolStatus.USER_ACTION_REQUIRED,
            CapriToolbox.find("system_cast_picker")?.status)
        assertEquals(CapriToolStatus.PLANNED,
            CapriToolbox.find("media_projection")?.status)
        assertEquals(CapriToolStatus.PLANNED,
            CapriToolbox.find("accessibility")?.status)
    }

    @Test fun usbCapabilitiesDistinguishInspectionFromDeviceControl() {
        assertEquals(CapriToolStatus.AVAILABLE, CapriToolbox.find("usb_inventory")?.status)
        assertEquals(CapriToolStatus.PLANNED, CapriToolbox.find("usb_device_control")?.status)
        assertTrue(CapriToolbox.find("usb_device_control")!!.approvalBoundary.contains("protocol"))
    }

    @Test fun futureEnvironmentalAndTermuxToolsRemainClearlyPlanned() {
        for (id in listOf("environment_observation", "camera_input", "microphone_input",
            "environment_assessment", "termux_bridge")) {
            assertEquals(CapriToolStatus.PLANNED, CapriToolbox.find(id)?.status)
        }
    }

    @Test fun everyToolExplainsItsApprovalBoundary() {
        assertTrue(CapriToolbox.tools.all {
            it.name.isNotBlank() && it.description.isNotBlank() && it.approvalBoundary.isNotBlank()
        })
    }

    @Test fun lookupAndGroupingAreDeterministic() {
        assertNotNull(CapriToolbox.find("speech_output"))
        assertNull(CapriToolbox.find("made_up_tool"))
        assertTrue(CapriToolbox.byCategory().containsKey("Displays"))
        assertEquals(3, CapriToolbox.byCategory()["Displays"]?.size)
    }
}
