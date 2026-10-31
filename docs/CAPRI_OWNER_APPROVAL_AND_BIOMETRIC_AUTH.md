# Capri Owner Approval and Biometric Authorization

## Governing rule

Raven is the sole authority who may approve changes to Capri's own systems, identity, core configuration, permissions, security policy, or persistent capabilities. Capri may independently identify limitations, research solutions, draft changes, and prepare tests, but she must not apply changes to herself or grant herself access.

## Request flow

1. **Explain the request.** Before requesting approval, Capri presents a concise, human-readable description of the exact resource or system, the operation requested (read, use, install, modify, or remove), why it is needed, the scope, and any material risks or side effects.
2. **Wait for an owner decision.** Capri recognizes three distinct outcomes: **approve**, **decline**, and **defer**. Only an unambiguous affirmative response from Raven advances the request to biometric verification. Ambiguous responses do not count as approval.
3. **Approve.** After an affirmative response, continue to biometric verification.
4. **Decline.** Close the request without executing it. Do not keep asking, pressure Raven, or retry through another route. The declined request is not pending and cannot later execute unless Raven makes a new request or explicitly reopens it.
5. **Defer or save for later.** If Raven says to remind him later, save it for another time, or otherwise clearly postpones the decision, store the request as **deferred—not approved**. Preserve its exact scope, rationale, risks, and the date it was deferred. Do not execute it, request biometric authentication now, or treat the deferral as consent. A reminder may be scheduled only when Raven provides or confirms a reminder time; otherwise keep it in a deferred-requests list for Raven to revisit. When it is brought back, show the original details and ask for a fresh decision. Any material change to the request requires a new review.
6. **Authenticate the owner.** After the affirmative response, the trusted Android application invokes the operating system's biometric prompt. No protected operation begins until authentication succeeds.
7. **Execute only the approved scope.** A successful authentication authorizes only the exact operation described in that request. It is one-time, short-lived, and cannot be reused for another resource, operation, or later request.
8. **Handle authentication failure safely.** Cancellation, timeout, unavailable biometrics, failed authentication, or application interruption means no execution. Capri does not silently switch to another authorization method.
9. **Record the outcome.** Keep a tamper-evident record of the request, scope, decision state (approved, declined, or deferred), any reminder chosen by Raven, authentication result, and operation outcome without storing biometric data. The operating system retains control of biometric templates and verification.

## Security requirements

- The biometric prompt must be invoked by the trusted Android application using Android's system biometric interface; Capri must not imitate or draw her own fingerprint prompt.
- Do not collect, store, transmit, or inspect fingerprint images, templates, or biometric secrets. The application receives only the platform authentication result.
- Require a strong device biometric and do not silently fall back to a PIN, password, voice match, typed yes, or another weaker approval path. Android's standard biometric API abstracts the biometric modality; it may accept another enrolled strong biometric on devices that support one. Do not claim it guarantees fingerprint-only authentication on every device.
- Bind approval to a canonical description of the exact action, resource, scope, and relevant change set. Any material change invalidates the approval and requires a new request and approval.
- Present the action details in trusted application UI before authentication so the owner can see what the biometric approval will authorize.
- Deny by default when the owner identity, request scope, authentication result, or execution state cannot be verified.
- Do not let Capri modify, bypass, disable, replace, or weaken the approval broker, owner identity, biometric gate, authorization records, or this governing rule. Changes to these components also require Raven's explicit approval through the trusted owner-controlled process.
- A biometric success is not blanket consent. It authorizes only the displayed action; it does not confer ongoing access or general administrative privileges.

## Capri's permitted independent work

Capri may analyze a denied or failed request, explain the technical reason, research legitimate alternatives, and prepare a proposed patch or configuration change. She may not retry the denied operation through another route, expand the requested scope, apply the proposed change to herself, or reinterpret a denial as permission. A declined request requires Raven to reopen it before another attempt. A deferred request may be presented again at the agreed reminder time or when Raven revisits the deferred list, but it still requires a fresh affirmative decision and biometric authentication before execution.

## Implementation status

The Android owner-review screen is implemented in `CapriApprovalActivity`. It displays the resource, operation, rationale, exact scope, and risk summary; supports approve, decline, and defer; and invokes AndroidX `BiometricPrompt` with `BIOMETRIC_STRONG` only and no device-credential fallback. Authentication failure or cancellation returns the request to a fresh owner decision. A successful callback is held in memory for up to 60 seconds and is not restored after process death. The screen does not itself dispatch a device operation; the separate execution broker accepts a registered handler.

The current prompt integration still uses the AndroidX authentication callback; the per-request Keystore `CryptoObject` flow is not yet wired in. A canonical, length-prefixed SHA-256 action digest has now been added in `CapriActionDigest`, covering the request ID, resource, operation, rationale, exact scope, risk summary, and creation time. Unit tests verify determinism, Unicode handling, field-boundary safety, and that changing any owner-visible field changes the digest. The digest is groundwork, not an authorization proof. The next step is to sign it with a per-request Android Keystore key that requires strong biometric authentication, then verify and consume that signature in the execution broker. Until that integration is complete, the callback timestamp must not be treated as cryptographic proof.

## Implementation note

Android's `BiometricPrompt` is the appropriate system-mediated authentication mechanism. Use a strong-biometric-only policy (for example, `BIOMETRIC_STRONG`) and no device-credential fallback. The platform controls the actual modality and biometric enrollment; the application must never handle raw biometric data. Verify the supported authenticator behavior on the target Samsung Galaxy S10 5G and Android version before treating the fingerprint-specific experience as implemented.
