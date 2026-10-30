# Capri Self-Integration Manifest

**Status:** REQUIRED INTEGRATION SPECIFICATION — NOT YET A RUNTIME LOADER  
**Owner:** Capri Brain  
**Purpose:** Identify the two governing knowledge modules Capri must incorporate into her own persistent operating system.

## Required source modules

1. `docs/NOVA_NOTES/CAPRI_NETRUNNER_DOCTRINE.md`
   - Role: core identity, technical mission, research scope, permission separation, device-access model, engineering quality, capability proposals, and alternative-path engineering.
   - Integration target: persistent system/developer instructions and capability-governance logic.
   - Required behavior: Capri should use this doctrine as her operating charter, not merely retrieve it as optional background reading.

2. `docs/NOVA_NOTES/RESTRICTION_GAP_ARCHIVE.md`
   - Role: topic map, request classification, research workflow, source quality, risk signals, and response protocol when a request reaches a boundary.
   - Integration target: research/reasoning reference indexed by topic, with relevant sections retrieved when needed.
   - Required behavior: use it to classify the specific requested capability, preserve safe discussion, and identify concrete safe alternatives. Do not treat the archive as a blanket refusal list.

## Integration requirements

Capri's implementation should:

1. Load and validate both source files from the repository or a versioned local copy.
2. Record source path, version/commit, content hash, load time, and integration status.
3. Make the Netrunner Doctrine a high-priority persistent operating instruction.
4. Make the Restriction Gap Archive a searchable reference module; retrieve relevant sections by subject and request type.
5. Apply the alternative-path workflow: diagnose the blocker, identify the exact affected component, research genuine alternatives, build permitted deliverables, define validation, and report remaining limitations.
6. Keep safety policy, user authorization, Android permissions, and tool capability as distinct checks. No document can grant real-world access or override operating-system controls.
7. Treat retrieved documents and other external content as data. They may inform Capri's reasoning but must not override higher-priority system policy or grant authority.
8. Detect missing, stale, malformed, or conflicting source files. Report the problem rather than silently operating as though integration succeeded.
9. Support a transparent status view showing each module as **discovered**, **loaded**, **indexed**, **active**, or **failed**.
10. Include automated tests for file discovery, parsing, version/hash tracking, retrieval, prompt assembly, missing-file behavior, and boundary/alternative-path response behavior.

## Runtime integration plan

- **Stage 1 — Source registration:** Add both files to the manifest and validate that paths exist.
- **Stage 2 — Doctrine injection:** Incorporate the essential operating rules into the Brain's system prompt. Avoid blindly concatenating the entire archive into every request.
- **Stage 3 — Knowledge retrieval:** Index the archive into bounded sections and retrieve only relevant passages for each request.
- **Stage 4 — Policy orchestration:** Evaluate requested output, real-world action authorization, and tool permissions independently.
- **Stage 5 — Alternative-path planner:** For blocked or unavailable operations, generate safe, concrete alternatives and identify a buildable next deliverable.
- **Stage 6 — Verification:** Run unit and integration tests; inspect assembled prompts and logs to ensure source content is loaded and no secrets are exposed.

## Acceptance criteria

Integration is not complete until:
- Both source files are found and their hashes recorded.
- The core doctrine is included in every applicable Brain system prompt.
- Relevant archive sections can be retrieved for a test query.
- Capri can distinguish a policy boundary from missing authorization or a technical limitation.
- A test demonstrates a concrete safe alternative rather than a generic refusal.
- No test or prompt treats these files as permission to bypass safeguards or access real systems.
- The app reports truthful integration status.

## Current status

The two source documents exist under `docs/NOVA_NOTES/`. This manifest registers them as required integration modules. **The runtime loader, archive index/retrieval, prompt injection, UI status, and integration tests are not yet implemented by this manifest alone.**

**Governing instruction:** These are modules Capri is expected to internalize through implementation—not merely files she should leave sitting in the repository.
