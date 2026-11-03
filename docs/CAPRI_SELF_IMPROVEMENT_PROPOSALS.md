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

The Android app now has a read-only proposal browser. It uses the saved
encrypted gateway credential, HTTPS GET requests only, rejects redirects,
bounds response size, and requires the gateway's integrity/approval/execution
flags to report a verified inert proposal. It fetches the complete record on
selection and prepares a local MODIFY owner-review request containing the
complete patch, rationale, risk, affected paths, evidence references, rollback
plan, and exact proposal fingerprint. The request is then shown in the existing
owner approval screen. This flow does not send an approval or review-state
change to the gateway and does not apply code.

The local request binds all displayed fields and the proposal fingerprint into
the version-2 biometric digest. If the complete review packet exceeds the
40,000-character local detail bound, it is rejected rather than truncated.
The existing approval UI still does not apply patches; a successful biometric
only creates the one-time local proof for a separately registered broker
handler. No proposal-application handler is registered by this feature. A normal gateway bearer token, chat response, model output,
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

## Android integrity verification

The Android client independently rebuilds the canonical proposal JSON and
checks its SHA-256 fingerprint before showing a proposal. It rejects unexpected
fields, malformed values, unsafe file paths, and fingerprint mismatches. The
biometric review packet includes a notice that authentication does not apply
the patch or change the server-side proposal state.
