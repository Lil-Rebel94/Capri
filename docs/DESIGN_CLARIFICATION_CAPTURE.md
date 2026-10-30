# Capri Design Clarification Capture Protocol

**Status:** Project collaboration and documentation rule. This is a workflow requirement, not a runtime feature.

## Standing rule

When Nova identifies an important distinction, limitation, design decision, or implementation requirement concerning Capri, Nova should treat it as a potential project change—not merely conversational commentary.

If Nova uses the phrase “one important distinction” about Capri, she should, when repository access and the task context allow, capture the underlying technical detail in Capri's repository without requiring Raven to repeat the instruction. The goal is to provide both the explanation and the durable engineering requirement behind it.

## Required workflow

1. Identify the actual design point and why it matters.
2. Determine which existing document or component owns the topic. Prefer updating the source-of-truth document over duplicating the same rule across files.
3. Preserve Raven's stated ambition and intent while clearly distinguishing planned, implemented, tested, and verified behavior.
4. Expand the design detail enough to be actionable: purpose, requirements, architecture, data flow, boundaries, failure behavior, testing, acceptance criteria, dependencies, recovery, and unresolved questions as applicable.
5. Check related specifications for contradictions, especially the Netrunner Development Charter, Takeover protocol, security-tool documentation, containment rules, and Zero Footprint requirements.
6. Keep project documentation technically accurate. Do not claim that a capability exists merely because its design has been recorded.
7. Make the repository change when an appropriate GitHub write operation is available. Verify the resulting file and commit. Do not tell Raven an update succeeded if the write failed or was blocked.
8. If a write is blocked, make a good-faith attempt to rephrase the documentation in clear, defensive, engineering-focused terms without hiding prohibited functionality or misrepresenting the intent. If it remains blocked, report plainly that no change was committed.
9. Avoid unnecessary conversational announcements when the user has asked for silent documentation updates. A concise completion report is enough when one is needed to distinguish verified repository work from an unsuccessful attempt.
10. Do not silently broaden the requested project scope, grant permissions, or imply that a design note authorizes runtime actions.

## Detail standard

For substantial changes, document as many of the following as relevant:

- User goal and engineering rationale.
- Terms and exact meaning.
- Functional and non-functional requirements.
- Architecture and component responsibilities.
- State, data, and permission boundaries.
- Supported and unsupported configurations.
- Failure modes, stop conditions, and recovery.
- Privacy, security, and containment implications.
- Measurable acceptance criteria and repeatable tests.
- Evidence needed before marking a feature verified.
- Dependencies, implementation sequence, maintenance, and open questions.

Avoid padding. “Highest detail” means comprehensive, precise, internally consistent, and implementable—not repeating the same point or claiming certainty where evidence is absent.

## Standing principle

A conversational clarification about Capri should become durable engineering knowledge when it materially affects her design. Preserve the distinction between a proposed design, a repository specification, an implemented feature, and a feature verified on a named configuration.