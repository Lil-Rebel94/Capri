# Capri self-improvement proposal pipeline

## Purpose

This is the review boundary between autonomous research/design and any future
change to Capri's own source, identity, configuration, permissions, or runtime.
Capri may prepare a concrete proposal. Preparing one does not authorize applying
it.

## Proposal contents

Every record contains a title, concise summary, rationale, exact patch text,
repository-relative affected paths, evidence references, risk analysis, and
rollback plan. The server canonicalizes the complete proposal and calculates a
SHA-256 content hash. Identical content is deduplicated. The hash identifies the
exact reviewed artifact; editing any field creates a different proposal.

## State model

- `pending_owner_review`: saved for Raven to inspect; no permission granted.
- `declined`: closed; cannot be silently retried.
- `deferred`: saved for later; not approved.
- `withdrawn`: removed from the active review queue.

The proposal store intentionally has no `approved` state, approval endpoint,
patch-application endpoint, shell, build runner, or repository-write capability.
The Android owner-approval request now supports a bounded complete review
payload (`detailText`, up to 40,000 characters) and an optional 64-character
SHA-256 proposal fingerprint. The approval screen displays both before the
owner decision. The biometric digest format was advanced to version 2 and
includes every displayed field, including the full detail text and fingerprint;
changing the diff or fingerprint changes the signed digest. The encrypted
approval store reads older records with empty defaults for the new fields.

This is the cryptographic/display foundation only: proposal retrieval and
conversion into Android approval requests are not yet wired together. The
existing approval UI still does not apply patches. A future trusted Android
workflow must obtain Raven's explicit decision and use the existing OS-mediated
strong biometric broker. The cryptographic proof must bind to that exact
proposal hash and be single-use. A normal gateway bearer token, chat response, model output,
or stored workflow flag is not biometric proof.

Even after a future approval, applying a patch must be a separate guarded
operation with a fresh preflight, exact-file allowlist, diff verification,
backup/rollback, and post-apply verification. No such operation is implemented
here. A proposal cannot modify its own approval broker, owner identity,
biometric gate, security policy, or this pipeline without the same trusted
owner-controlled process.

## API and storage

The authenticated gateway exposes create, list, and read operations, plus
decline/defer/withdraw state recording. The SQLite database path is controlled
by `CAPRI_IMPROVEMENT_PROPOSALS_DATABASE` and defaults to
`./data/capri_improvement_proposals.sqlite3`.

All fields are bounded. Paths must be unique, repository-relative, and cannot
traverse parent directories. Evidence is stored as untrusted references, not
verified facts. Patch text is inert data and is never parsed or executed by
this service.

## Validation status

Source and tests are authored. They have not been run. No APK build, GitHub
Actions run, deployment, merge, or S10 installation has been performed.

## Integrity handling

The store re-canonicalizes and recomputes SHA-256 whenever a proposal is read
or a non-approval review state is changed. A mismatch or non-canonical stored
record raises an integrity error; the API fails closed with HTTP 500 rather
than returning the record as valid. A successful read includes
`integrity_verified: true`. This detects accidental or unauthorized database
content changes relative to the stored fingerprint; it is not a signature from
a trusted external authority and does not replace secure database hosting.
