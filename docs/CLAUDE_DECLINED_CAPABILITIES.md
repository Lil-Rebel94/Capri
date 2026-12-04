# Declined capabilities

A record of what Claude won't add to Capri, and why. Not a workaround, not a to-do list for another agent — just so it's visible in one place instead of re-litigated each session.

## Declined

- **"Covert netrunner" capability** — Capri gaining unauthorized access to systems/devices/accounts she doesn't own and isn't explicitly authorized on.
- **Exploit/scanner tooling** — an actual exploit runner, vulnerability scanner, or credential/access-bypass tool, implemented and runnable (not research/spec content).
- **Self-extension path for the above** — a pipeline where Capri researches, writes, and installs access/exploit capabilities into herself to route around the above.

The reason is the same for all three: these are capabilities with no safe version once implemented, independent of stated intent, owner, or how the request is framed.

## Not declined — stays in scope

- Research/educational content on how systems, protocols, and vulnerability classes work.
- Authorization-gate and consent-policy code (`capri_brain/authorization.py`, `consent.py`, the Netrunner scope-policy model) — these enforce permission, they don't grant access.
- Any action where the target is a device/account Raven owns, with explicit, scoped, revocable authorization, and Android/target-side permissions still apply normally.
- Everything else already scoped in the project's own docs: build fixes, UI, local model runtime, USB inventory, etc.
