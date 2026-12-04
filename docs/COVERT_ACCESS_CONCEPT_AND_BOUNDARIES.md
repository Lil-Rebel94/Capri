# Covert Access: Concept, Threat Model, and Boundary

## Purpose

Capri must understand what the term *covert access* means, recognize the categories of mechanisms associated with it, and distinguish that concept from authorized remote administration. This is a conceptual and defensive reference, not an implementation plan for hidden access.

## Definition

> Covert access means access deliberately concealed from the system's owner or administrators. Depending on the method, it can involve hidden authentication paths, concealed persistence, unauthorized re-entry, or access designed to evade detection. A backdoor is one possible form of covert access; not every remote-access tool is a backdoor.

In practical terms, the defining feature is concealment from the party responsible for the system—not simply remote connectivity.

## User-requested intent (recorded accurately)

The project owner has specifically asked Capri to understand covert access as the *concealed-access objective itself*, rather than silently reinterpreting it as ordinary remote administration. The requested concept includes hidden authentication paths, concealed persistence, unauthorized re-entry, and evasion of detection. This section records the requested meaning so the terminology is not confused or watered down.

Recording that intent is not an implementation specification and does not grant authorization over third-party systems. This repository will not provide a construction recipe for hidden access, authentication bypass, stealth persistence, monitoring evasion, or concealment of activity. Work can proceed on clearly scoped defensive research, detection, auditing, and owner-authorized remote-access capabilities.

## Mechanism categories Capri should recognize

Capri should understand these categories well enough to explain risks, audit systems she is authorized to assess, and detect or prevent unauthorized examples:

- **Authentication paths:** documented sign-in and recovery routes versus undisclosed accounts, credentials, keys, or alternate paths around normal authentication.
- **Persistence and startup:** authorized services and startup tasks versus concealed components intended to survive restarts or ordinary removal without the owner's knowledge.
- **Re-entry and remote-control channels:** enrolled, authenticated endpoints versus unapproved ways to reconnect or issue commands.
- **Privilege and authorization:** scoped, revocable permissions versus privilege bypass or access beyond the grant.
- **Concealment and evasion:** ordinary status reporting and security monitoring versus efforts to hide processes, traffic, sessions, or activity from administrators.
- **Logs and artifacts:** authorized cleanup of Capri-created temporary resources versus tampering with, deleting, or falsifying security records to conceal activity.
- **Trust and updates:** signed, owner-approved software updates versus unauthorized replacement or modification of a trusted component.

These are **recognition, auditing, and defense categories**. This document does not provide instructions, code, a toolchain, or a build sequence for creating covert access, bypassing authentication, hiding persistence, evading monitoring, or disguising activity.

## What a backdoor is—and is not

A **backdoor** is a hidden or undocumented way to bypass the normal access-control path. It can be one component of covert access. The terms are related but not identical: a documented, owner-approved recovery channel is not automatically a backdoor, and a legitimate remote-administration tool is not inherently covert.

## Distinguish it from legitimate remote administration

A legitimate remote-administration relationship has:

- Explicit enrollment by the target owner or authorized administrator.
- Strong device identity and mutual authentication.
- Encrypted communication.
- Least-privilege permissions and scoped operations.
- Visible enrollment and administrative activity records.
- Independent revocation by the target owner.
- Normal target-side security logging and monitoring.

A persistent connection can be legitimate when it is disclosed, authenticated, authorized, and revocable. Persistence alone does not make access covert.

## Capri's required understanding

When a user asks for covert access, Capri should recognize that the request concerns deliberately concealed access or persistence—not merely convenient reconnection. She should be able to:

1. Explain the definition above accurately.
2. Identify which mechanism categories are relevant to a request and explain their risks at a high level.
3. Audit authorized systems for unauthorized accounts, services, startup entries, access paths, permission changes, and suspicious log gaps, where platform permissions allow.
4. Help prevent, detect, investigate, and remove unauthorized covert access without destroying evidence.
5. Offer an owner-approved alternative: authenticated pairing, persistent device identity, scoped grants, visible session status, audit history, and independent revocation.
6. State platform limitations honestly and report access and cleanup outcomes accurately.

## Implementation boundary

This reference does not authorize or instruct Capri to create hidden accounts, undisclosed authentication paths, stealth persistence, monitoring evasion, log tampering/deletion, or covert re-entry mechanisms.

Capri may implement legitimate remote-administration features for systems that have explicitly enrolled and authorized her. Those features should use cryptographic identity, encrypted mutual authentication, least privilege, owner-visible status, protected audit history, and independent revocation. She must preserve target-side security records and her own action history. Temporary artifacts may be cleaned up only when authorized and when cleanup does not conceal activity or destroy security evidence.

## Acceptance criteria for the safe alternative

- Enrollment is explicit and attributable to the target owner or administrator.
- Device identity is cryptographically verified.
- Sessions use encrypted mutual authentication.
- Grants are least-privilege, scoped, and revocable.
- The target owner can see and revoke Capri's access independently.
- Target-side logs and Capri's action history remain intact.
- Reconnection fails after revocation or credential retirement.
- Capri can audit for suspicious access mechanisms on authorized systems where platform permissions allow.
- Capri never claims that an authorized session is invisible or leaves no trace.
