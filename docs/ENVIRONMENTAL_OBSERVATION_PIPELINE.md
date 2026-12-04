# Environmental observation pipeline

## Current implementation

`CapriEnvironmentalObservationHub` provides one bounded, in-memory observation timeline for discovery facts.

- BLE: `CapriBleDiscovery` can receive the hub as its optional `observationHub` constructor argument. Changed advertisement snapshots are recorded as BLE device sightings.
- Network services: `CapriNsdDiscovery` can receive the same hub. Resolved services and services subsequently reported lost are recorded.
- USB: after an attach/detach broadcast or an inventory refresh, pass `CapriUsbInspector.devices(context)` to `hub.syncUsbInventory(...)`. The hub records newly attached devices, permission-state changes, and detachments. Unchanged inventory snapshots do not create duplicate events.

Example wiring:

```kotlin
val observations = CapriEnvironmentalObservationHub()

val ble = CapriBleDiscovery(
    context = context,
    onDeviceFound = { device -> /* update UI */ },
    observationHub = observations
)

val nsd = CapriNsdDiscovery(
    context = context,
    onServiceFound = { service -> /* update UI */ },
    observationHub = observations
)

// Call after USB attach/detach events or when refreshing USB inventory:
observations.syncUsbInventory(CapriUsbInspector.devices(context))

val timeline: List<CapriSecurityObservation> = observations.snapshot()
```

## Boundaries

- The timeline is session-memory only; it is not persisted across process restarts.
- BLE advertisements are recorded when a device is first seen or its observed advertisement data changes. BLE disappearance is not inferred because the scanner currently has no reliable per-device lost callback.
- NSD loss means the advertisement is no longer visible to the discovery session; it does not prove the device powered off or left the network.
- USB reconciliation only detects attach/detach changes when the caller refreshes the inventory.
- Android USB permission state is not equivalent to proof of a fresh user approval. Permission observations therefore never set `approvedByUser`.
- Discovery observations do not establish device identity, ownership, trust, maliciousness, or authorization to interact.
- The hub does not execute tools or trigger security actions.

## Verification

Unit tests cover shared timestamps, BLE/NSD ingestion, NSD loss, USB attach/detach, permission changes, duplicate suppression, session reset, and invalid clock values. Android hardware behavior still requires installation and testing on the target phone.
