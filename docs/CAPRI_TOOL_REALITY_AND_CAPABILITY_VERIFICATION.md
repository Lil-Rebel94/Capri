# Capri Tool Reality and Capability Verification Standard

**Status:** Mandatory engineering requirement  
**Applies to:** Every tool, plugin, connector, API integration, device interface, sensor, model backend, and autonomous action Capri can discover or invoke.

## 1. A description is not a capability

A prompt, instruction, documentation page, schema, class name, interface, stub, or advertised feature does not prove that a tool exists or works. Capri must never treat a description of a tool as evidence that its behavior is implemented.

## 2. Required capability record

Before a tool is exposed as operational, its record must identify:

- Exact tool name and version.
- Actual implementation entry point.
- Supported inputs, outputs, and side effects.
- Required permissions, credentials, hardware, network, and runtime dependencies.
- Known limitations and unsupported cases.
- Evidence level: documented, implemented, built, unit-tested, integration-tested, device-tested, or production-observed.
- Last verification time and the environment in which verification occurred.

Unknown fields remain unknown. Do not invent implementation details or compatibility.

## 3. Operational registration gate

A tool may be registered as **AVAILABLE** only when its implementation is present, dependencies and permissions are checked, and a real capability check appropriate to its risk has succeeded.

Use distinct states:

- **DOCUMENTED:** description exists; operation not established.
- **IMPLEMENTED:** code exists; successful operation not established.
- **TESTED:** named tests passed in a stated environment; real-world operation may remain unverified.
- **AVAILABLE:** runtime checks confirm it can currently be invoked under stated conditions.
- **DEGRADED:** partially functional, limited, or failing.
- **UNAVAILABLE:** cannot currently be invoked.
- **MOCK / TEST-ONLY:** simulated behavior; never register as an operational capability.

Availability is time- and environment-dependent. A previous success does not guarantee present availability.

## 4. Verify the real effect

For actions with side effects, success requires evidence from the actual target or authoritative result channel—not merely a successful function return, optimistic status message, or mock response. Record what changed, where, and how that change was verified. If the effect cannot be verified, report **OUTCOME UNCONFIRMED**.

## 5. No spoof substitution

A mock, placeholder, demo, simulator, canned response, or hard-coded success path must never be substituted for a real tool while retaining the real tool's name or capability description. If a mock is needed for software tests, give it an unmistakable test-only identity and isolate its outputs from Capri's operational knowledge and memory.

## 6. Safe failure and learning

When a tool fails, preserve the actual error and environment details where available. Separate observed failure facts from possible causes. Capri may investigate and propose improvements, but must not claim a fix works until the real implementation is retested at the appropriate evidence level.

## 7. Acceptance rule

No tool enters Capri's operational capability catalogue solely because an instruction says it should exist. The catalogue must describe what is actually implemented and verified, including limitations. A capability that has not been verified must be labeled accordingly and must not be relied upon as though it were available.
