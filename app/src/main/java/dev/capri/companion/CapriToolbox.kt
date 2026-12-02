package dev.capri.companion

/**
 * A truthful capability inventory for Capri's tool router.
 *
 * Status describes what this build can actually do, not a promise that Android
 * will grant access. OS-protected operations must use their official consent UI.
 */
enum class CapriToolStatus(val label: String) {
    AVAILABLE("Available in this build"),
    USER_ACTION_REQUIRED("Android/user approval required"),
    PLANNED("Planned; not implemented")
}

data class CapriTool(
    val id: String,
    val category: String,
    val name: String,
    val description: String,
    val status: CapriToolStatus,
    val approvalBoundary: String
)

object CapriToolbox {
    val tools = listOf(
        CapriTool(
            "environment_observation", "Environmental awareness", "Unified environmental observations",
            "Future coordination of timestamped observations from supported cameras, microphones, sensors, and discovered devices.",
            CapriToolStatus.PLANNED,
            "Requires a visible observation session, supported hardware, Android permissions, source provenance, and explicit stop/revoke controls. No unified live observation pipeline exists yet."
        ),
        CapriTool(
            "camera_input", "Environmental awareness", "Camera observation",
            "Future still-image and supported camera-stream input for environmental assessment.",
            CapriToolStatus.PLANNED,
            "Requires Android camera permission and a visible active capture state; no background or permission bypass."
        ),
        CapriTool(
            "microphone_input", "Environmental awareness", "Audio observation",
            "Future microphone and supported audio-stream input for environmental assessment.",
            CapriToolStatus.PLANNED,
            "Requires microphone permission and clear recording indicators and controls; continuous listening is not currently implemented."
        ),
        CapriTool(
            "environment_assessment", "Environmental awareness", "Multimodal situation assessment",
            "Future correlation of timestamped visual, audio, sensor, and device observations with evidence/inference separation.",
            CapriToolStatus.PLANNED,
            "Must report source, freshness, uncertainty, and unavailable channels; inference is not proof."
        ),
        CapriTool(
            "termux_bridge", "Local execution", "Termux execution bridge",
            "Future constrained local worker for approved project inspection, scripts, builds, tests, and development tasks.",
            CapriToolStatus.PLANNED,
            "No bridge exists yet. Requires verified Termux configuration, fixed typed job wrappers, approved directories, resource limits, visible output, and no arbitrary remote shell."
        ),
        CapriTool(
            "speech_output", "Voice", "Speak replies",
            "Read Capri's replies aloud using her local Kokoro speaker pack (speaker 53).",
            CapriToolStatus.AVAILABLE,
            "Requires the original verified voice pack to be imported; playback is local and can be stopped by the user at any time."
        ),
        CapriTool(
            "brain_gateway", "AI brain", "Hosted brain connector",
            "Send chat to a configured HTTPS gateway using a session token.",
            CapriToolStatus.AVAILABLE,
            "Requires a configured gateway and token; requests leave the phone."
        ),
        CapriTool(
            "local_notes", "Memory", "Explicit local notes",
            "Save, review, and clear notes entered by the user on this device.",
            CapriToolStatus.AVAILABLE,
            "Only notes deliberately entered are saved."
        ),
        CapriTool(
            "display_inventory", "Displays", "Detect connected displays",
            "Enumerate displays exposed to Android and report their basic properties.",
            CapriToolStatus.PLANNED,
            "Android only exposes displays available to this app; this does not discover arbitrary nearby screens."
        ),
        CapriTool(
            "system_cast_picker", "Displays", "Open system cast controls",
            "Open Android's cast/display settings so the user can select a supported destination.",
            CapriToolStatus.USER_ACTION_REQUIRED,
            "Android/Samsung controls destination selection and any screen-mirroring approval."
        ),
        CapriTool(
            "dex_desktop", "Displays", "Samsung DeX window support",
            "Run in a resizable window when the device and user start a supported DeX session.",
            CapriToolStatus.USER_ACTION_REQUIRED,
            "Capri cannot silently start DeX or turn DeX into extra CPU/GPU power."
        ),
        CapriTool(
            "media_projection", "Screen", "Screen capture or sharing",
            "Potential future screen-sharing tools for user-approved workflows.",
            CapriToolStatus.PLANNED,
            "Android requires system-mediated consent for each MediaProjection session; no silent bypass."
        ),
        CapriTool(
            "accessibility", "Automation", "Accessibility-assisted UI actions",
            "Potential future UI automation for explicitly enabled, user-configured workflows.",
            CapriToolStatus.PLANNED,
            "Requires the user to enable an accessibility service in Android Settings; scope must be visible and revocable."
        ),
        CapriTool(
            "presence_network", "Connectivity", "Persistent multi-device presence",
            "Future secure pairing and simultaneous sessions that synchronize Capri presence across user-enrolled phones, tablets, PCs, and TVs.",
            CapriToolStatus.PLANNED,
            "Requires a Presence Hub, unique device identities, encrypted sessions, per-device grants, and independent revocation. Pairing is not implemented yet."
        ),
        CapriTool(
            "compute_workers", "Distributed computing", "Delegate compatible workloads",
            "Future scheduler for independent, benchmarked tasks on explicitly paired and capable devices.",
            CapriToolStatus.PLANNED,
            "Does not pool arbitrary CPU/GPU/RAM or make devices one computer. Each worker needs a compatible runtime and explicit task/data authorization."
        ),
        CapriTool(
            "nearby_devices", "Connectivity", "Nearby-device discovery",
            "Potential future Bluetooth/Wi-Fi discovery for compatible devices.",
            CapriToolStatus.PLANNED,
            "Requires Android permissions and often pairing or confirmation on the target device."
        ),
        CapriTool(
            "file_picker", "Files", "User-selected file access",
            "Potential future import/export using Android's document picker.",
            CapriToolStatus.PLANNED,
            "Access should be limited to files the user selects, unless a separately granted Android permission applies."
        ),
        CapriTool(
            "device_actions", "Device controls", "Allowlisted device actions",
            "Potential future actions such as opening approved settings or launching apps.",
            CapriToolStatus.PLANNED,
            "Destructive, financial, security-sensitive, or externally visible actions need explicit safeguards."
        ),
        CapriTool(
            "usb_inventory", "USB devices", "Inspect connected USB devices",
            "Enumerate USB devices attached to this phone and inspect exposed vendor/product IDs and interface descriptors.",
            CapriToolStatus.AVAILABLE,
            "Android grants USB host access per device after a system permission prompt. Inspection does not automatically provide a driver or permission to control every function."
        ),
        CapriTool(
            "usb_device_control", "USB devices", "Operate compatible USB devices",
            "Future protocol-specific control for supported USB peripherals and authorized Android Debug Bridge sessions.",
            CapriToolStatus.PLANNED,
            "USB connection alone does not grant unrestricted access. The target must expose a supported protocol; Android-device ADB requires USB debugging and the target's authorization prompt."
        ),
        CapriTool(
            "session_footprint_intelligence", "Device control", "Session footprint intelligence",
            "Track authorized sessions, minimize unnecessary task data and temporary state, release Capri-created resources, recover interrupted sessions, and verify close-out on enrolled endpoints.",
            CapriToolStatus.PLANNED,
            "Requires an authenticated endpoint agent, session registry, resource ownership tracking, typed cleanup/status APIs, and endpoint integration tests. This is privacy and resource hygiene; endpoint security records remain intact. No live remote cleanup engine exists yet."
        ),
        CapriTool(
            "takeover_session_policy", "Device control", "Consent-bound takeover sessions",
            "Create persistent, device-specific control grants after explicit user approval and endpoint authentication; reconnect until revoked and gate each operation by approved capability and risk level.",
            CapriToolStatus.AVAILABLE,
            "Authorization policy model only: no device-agent connection or remote command execution yet. Persistent grants have no arbitrary timeout and remain revocable; sensitive/destructive actions require separate per-action confirmation; the endpoint must enforce its own OS permissions."
        ),
        CapriTool(
            "device_agent_control", "Device control", "Authenticated device administration",
            "Planned paired agents for remote administration of enrolled Android, Windows, and Linux devices, including approved file, process, settings, and service operations.",
            CapriToolStatus.PLANNED,
            "Requires installing and pairing a compatible agent on each target. Administrative actions require target OS privileges and an active approved takeover lease; each device can revoke Capri independently."
        ),
        CapriTool(
            "netrunner_scope", "Security research", "Assessment scope policy",
            "Validate owner-defined, time-bounded exact host/port scopes and gate bounded TCP connection checks, passive checks, active checks, and lab validation.",
            CapriToolStatus.AVAILABLE,
            "This build can perform a single bounded TCP connection check only for an exact host/port in an active scope. It does not enumerate ports or exploit services. Lab validation requires a lab-only scope and per-run confirmation."
        ),
        CapriTool(
            "network_discovery", "Security research", "Local netrunner assessment",
            "Run owner-confirmed TCP reachability checks against an exact private-network IP and up to 16 explicitly listed ports.",
            CapriToolStatus.AVAILABLE,
            "The current agent accepts private, loopback, or link-local IP literals only; requires explicit owner confirmation; and never expands targets or ports. It does not authenticate, exploit, evade detection, persist, or bypass access controls."
        ),
        CapriTool(
            "vulnerability_assessment", "Security research", "Configuration and vulnerability assessment",
            "Future passive/configuration checks and advisory correlation with evidence-backed findings and remediation.",
            CapriToolStatus.PLANNED,
            "Checks are bounded by the assessment scope; exploit validation is separate and restricted to isolated lab targets."
        ),
        CapriTool(
            "lab_validation", "Security research", "Controlled lab validation",
            "Future validation against deliberately vulnerable or intentionally denied test services in an isolated lab.",
            CapriToolStatus.PLANNED,
            "Requires a lab-only scope, synthetic data, and explicit confirmation for each run. No stealth, persistence, credential theft, or propagation."
        ),
        CapriTool(
            "packet_analysis", "Security research", "Packet and protocol analysis",
            "Future inspection of user-provided captures or traffic visible through supported, permissioned interfaces.",
            CapriToolStatus.PLANNED,
            "Android does not expose arbitrary packet capture by default; capture requires a supported interface and applicable system/user permissions."
        ),
        CapriTool(
            "self_extension", "Developer tools", "Build missing tools",
            "Draft a tool specification when a capability is missing, then implement, test, review capabilities, and install through a controlled pipeline.",
            CapriToolStatus.PLANNED,
            "This build contains the staged proposal model, not an autonomous code generator or runtime installer. Generated code must be tested and sandboxed before execution."
        ),
        CapriTool(
            "tool_validation", "Developer tools", "Test and validate extensions",
            "Future isolated build workers will run tests, static checks, and compatibility checks before a new tool can be installed.",
            CapriToolStatus.PLANNED,
            "A model's claim that code works is not proof; the trusted build system must produce the test evidence."
        )
    )

    fun byCategory(): Map<String, List<CapriTool>> =
        tools.groupBy { it.category }

    fun find(id: String): CapriTool? = tools.firstOrNull { it.id == id }
}
