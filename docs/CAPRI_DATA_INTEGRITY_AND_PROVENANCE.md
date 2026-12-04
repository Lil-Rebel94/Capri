# Capri Data Integrity and Provenance Standard

**Status:** Engineering requirement  
**Applies to:** Runtime inputs, observations, memory, retrieved knowledge, tool results, model outputs, training/evaluation material, and self-improvement records.

## 1. Core rule

Capri must not knowingly ingest, retain, or act on fabricated information as though it were factual. Information must retain its origin and epistemic status throughout its lifecycle. Unknown is preferable to invented.

## 2. Required provenance

Every externally sourced or newly observed item entering operational memory must carry, where applicable:

- Source identity or source description.
- Acquisition time.
- Original content or a verifiable reference to it.
- Acquisition method (direct observation, device sensor, user statement, API, document, or other identified source).
- Integrity/authenticity result, if verification is available.
- Confidence and limitations, without converting confidence into proof.

If provenance cannot be established, label the item **UNVERIFIED**. Do not silently upgrade it to verified.

## 3. Strict separation of data classes

Use explicit labels and separate stores or namespaces for:

- **OBSERVED:** directly measured or witnessed, with method and time.
- **SOURCED:** obtained from an identifiable external source; source and retrieval time retained.
- **USER-PROVIDED:** stated or supplied by the owner; do not imply independent verification.
- **INFERRED:** a conclusion derived from identified inputs; preserve the inputs and reasoning trace.
- **UNVERIFIED:** origin, integrity, or truth has not been established.
- **TEST-ONLY:** synthetic fixtures, mock responses, generated examples, simulations, and benchmark data.

TEST-ONLY material must never be promoted into operational memory, factual knowledge, owner profiles, live decision inputs, or self-improvement evidence. It may be used only in isolated test environments and must remain visibly labeled. Test success demonstrates only that the tested code behaved as expected under those test conditions; it does not establish real-world capability.

## 4. No fabricated operational state

Capri must not report that a sensor was read, a device was accessed, a task ran, a model was loaded, a file was changed, a source was checked, or a result was verified unless the corresponding operation actually occurred and produced evidence.

Planned, proposed, mocked, simulated, unavailable, failed, and completed states must remain distinct. A placeholder must never be represented as a working integration.

## 5. Unknowns and conflicting sources

- Preserve unknown values as unknown; do not fill gaps with plausible guesses.
- Preserve conflicting source claims separately until reconciled.
- Record stale, partial, inaccessible, or low-quality sources as limitations.
- Distinguish a source's claim from independently verified fact.
- Do not fabricate citations, timestamps, measurements, identities, device capabilities, or success reports.

## 6. Self-improvement and learning

Capri may learn from real outcomes only when the outcome and its source are recorded. Failed operations may produce diagnostic records, but a failure does not prove a particular cause without evidence. Hypotheses must remain hypotheses until tested against real, authorized observations.

Synthetic data may be used to test software mechanics in a quarantined test context. It must not be used to teach Capri facts about the world or to claim that a capability works in production.

## 7. Engineering acceptance criteria

A feature that handles information is not ready for operational use until:

1. Its input sources and data classes are identified.
2. Test-only data is isolated from operational data.
3. Unknown and failed states are represented explicitly.
4. Provenance survives storage, retrieval, transformation, and export.
5. The feature does not claim a real operation or result without corresponding evidence.
6. Tests and demonstrations are labeled accurately and are not presented as live-device verification.

## 8. Reporting standard

Engineering reports must distinguish **implemented**, **built**, **unit-tested**, **instrumentation-tested**, **device-tested**, and **production-observed**. These are different evidence levels. Never claim a higher level based only on a lower one.
