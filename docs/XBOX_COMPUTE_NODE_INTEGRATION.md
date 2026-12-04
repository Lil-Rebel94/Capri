# Xbox Series X Compute Node Integration

Status: approved architecture direction; implementation and Series X validation pending.
Priority: high — bring forward after the current local-brain connection is usable.

## Product decision

Capri remains one companion with one identity, personality, memory, permissions, and conversation. The Samsung S10 remains her primary body and control center. An Xbox Series X in Developer Mode becomes an optional second-home compute node that Capri can discover, connect to, dispatch work to, monitor, and disconnect from without Raven manually relaying prompts or results.

The Xbox is not a second Capri, does not own the canonical memory, and does not replace the phone's authority layer. It supplies additional inference and bounded compute resources.

## Desired user experience

- Raven performs the initial one-time Xbox Developer Mode setup and installs/opens the approved Xbox worker.
- After that, Capri automatically discovers the paired Xbox on the local network, authenticates, checks its health/capabilities, and connects when available.
- Capri routes eligible inference or compute jobs to the Xbox without asking Raven to copy prompts, open a browser, or manually transfer results.
- Capri can switch between phone-local inference, Xbox inference, and an explicitly configured remote provider according to availability and user policy.
- If the Xbox disconnects, becomes unavailable, overheats, runs out of memory, or rejects a job, Capri records the failure and falls back only to a permitted route. She must never silently claim that Xbox work completed.
- Job state, canonical memory, personality, approvals, and conversation history remain on the phone (with user-approved backup where configured). The Xbox receives only the context necessary for each job.
- Capri exposes Xbox availability, current workload, selected model, errors, and disconnect controls in her existing UI without changing her identity or normal companion experience.

## Mode switching: important boundary

"Automatic switching" means Capri automatically switches compute routing between already available backends. It does not mean Capri silently changes the physical console between Retail Mode and Developer Mode.

Entering Developer Mode or returning to Retail Mode requires a console-level mode switch and restart. The initial design must not attempt to bypass that process or take over the console UI. Raven chooses when to place the Xbox in Developer Mode. When the console is in Retail Mode, Capri treats the Xbox compute node as unavailable.

## Xbox worker strategy

Investigate and prototype in this order:

1. **xllama** — https://github.com/gianlucamazza/xllama
   - Strong first candidate because it provides GGUF/llama.cpp and ONNX Runtime inference plus an opt-in OpenAI-compatible LAN API.
   - Its documentation describes the LAN API, health, model discovery, chat completions, embeddings, model pull, and foreground-only operation.
   - Important validation caveat: its detailed constraints and benchmark documentation says Series S has been measured and Series X is not yet validated. Do not assume Series S numbers or GPU behavior transfer to Series X.
2. **Vessa community proof of concept** — https://www.reddit.com/r/XboxRetailHome/comments/1xm60g7/i_got_a_4b_ai_model_running_fully_offline_on_my/
   - A community report of local Gemma 3 4B and Phi-4-mini inference on Series X. Treat as a promising lead, not independently reproduced evidence or a deployable package.
3. **Pithos** — https://github.com/benmaster82/Pithos
   - Useful research into Direct3D 12 GPU inference and a local API on Xbox One S. It is not a drop-in Series X worker and its current model support is limited; use as an implementation reference, not the assumed production backend.
4. **XCP** — https://github.com/Daniele-Cangi/xcp-xbox
   - Potential later-stage bounded CPU/GPU workload execution and agent development integration. It is a separate external-controller/worker architecture, not a model running as Capri on Xbox. The public reconstructed packages still require fresh Xbox reproduction.

Do not commit Capri to one vendor/project until a Series X proof of concept demonstrates the actual model, memory, performance, network API, and lifecycle.

## Network and service architecture

    Capri Android (canonical identity, memory, permissions, scheduler)
              |
              | authenticated local-network API
              v
    Xbox Series X Developer Mode worker
              |
              +-- local model inference
              +-- embeddings / supported model tasks
              +-- bounded compute jobs (future XCP adapter)
              |
              v
    structured response + metrics + job receipt

- Prefer a documented OpenAI-compatible API for initial inference integration.
- Use local-network-only binding; never expose the worker to the public internet.
- Pair once using a short-lived pairing code or owner-confirmed device enrollment. Store a unique revocable credential in Android secure storage and Xbox app-local storage as appropriate.
- Require TLS where the Xbox runtime supports it. If a local prototype cannot support TLS, use a tightly scoped LAN-only transport and pairing secret, document the limitation, and do not port-forward it.
- Authenticate every request. Do not ship an unauthenticated inference endpoint as the production integration.
- Add discovery using an explicit paired-device record and supported local-network discovery (for example, NSD/mDNS where available); also allow manual IP/port entry as a fallback.
- Keep the Xbox endpoint opt-in and visibly active. Do not assume the Xbox LAN API is enabled by default.
- Add version/capability negotiation, health checks, request IDs, timeouts, cancellation, bounded payload sizes, and structured errors.
- Never send provider credentials, Android secrets, unrelated private files, or the entire memory store to the Xbox.
- The phone validates responses and records source/model/backend metadata. Treat returned model output as untrusted content, not authority to execute tools.

## Automatic compute router

Introduce a backend abstraction with these targets:

- PHONE_LOCAL
- XBOX_LOCAL
- REMOTE_OPTIONAL

The router should:
1. Read Raven's backend policy and per-task permissions.
2. Check backend availability, model suitability, free memory, queue depth, and current load.
3. Choose a permitted backend using task type and resource policy.
4. Send the minimum required context with a request ID.
5. Stream or receive the result, validate completion, and attach backend metadata.
6. On timeout/disconnect/resource failure, retry or fall back only according to Raven's configured policy.
7. Save final conversation and memory updates on the phone, not solely on the Xbox.

Default preference should be local-first: use the Xbox when paired, ready, and suitable; otherwise use the phone's local model. Remote inference remains optional and must not be silently substituted for a local-only session.

## Overnight work mode

Goal: Raven can put the Xbox in Developer Mode, open the Capri/Xbox worker, and leave the console running overnight. Capri can then process queued, owner-authorized learning, research, drafting, coding, tests in an isolated workspace, and other reversible tasks without Raven manually supervising each prompt.

Important platform limitation:
- UWP apps are generally suspended when moved out of the foreground. xllama's own LAN API documentation says its listener is foreground-only and stops when the app leaves the foreground.
- Therefore the first overnight prototype must keep the worker app foregrounded and verify the console's power/sleep behavior on the actual Series X. Do not assume a background service or guaranteed wake-on-LAN.
- If the worker is suspended, terminated, or the console sleeps/restarts, Capri must pause queued jobs safely, preserve job state on the phone, and resume when the worker is reachable again.
- Long-running background execution must not rely on unsupported Extended Execution behavior or undocumented loopholes.

Overnight scheduler requirements:
- Raven explicitly enables/disables an overnight work window.
- Raven chooses allowed job categories and resource/time budgets.
- Default scope: learning, research, drafting, coding, tests in an isolated workspace, and other reversible tasks.
- External actions, installs, account changes, purchases, device control, destructive changes, or publishing still require explicit owner approval.
- Job queue persists on the phone; each job has a deadline, cancellation token, bounded resource/time budget, and checkpoint.
- Capri reports what ran, what completed, what failed, what was merely drafted, and what needs approval.
- Provide immediate pause/stop/disconnect controls from the phone when connected. If the phone disconnects, the Xbox worker follows its bounded job policy and does not expand permissions.

## Performance and safety requirements

- Measure actual Series X performance rather than extrapolating from Series S, Xbox One S, PC benchmarks, or theoretical GPU specs.
- Benchmark model load time, tokens/second, prompt throughput, memory use, GPU allocation, thermals, stability, and sustained overnight behavior.
- Start with small known-good quantized models; test larger models only after memory headroom is measured.
- Do not assume DirectML GPU execution is faster than CPU inference. Measure each supported model/quantization/backend.
- Enforce one compute admission/queue to avoid concurrent workloads exhausting memory.
- Avoid modifying Retail Mode, game installations, user saves, Xbox accounts, or console firmware.
- No jailbreak, security bypass, hidden persistence, arbitrary shell, or unauthorized access.
- Keep a clear activity log and a safe shutdown/disconnect path.

## Phased acceptance criteria

### Phase 1 — Series X proof of concept
- Identify a currently maintained worker package and install path.
- Launch one supported model directly on the physical Series X in Developer Mode.
- Verify actual inference and collect repeatable metrics.
- Verify the worker's foreground/background and sleep behavior.
- No Capri repo integration yet until the worker is proven.

### Phase 2 — Phone-to-Xbox connection
- Add authenticated pairing, discovery, health/status, model discovery, and chat completion from Capri's Android app.
- Demonstrate a prompt sent from the S10 and a real model response returned from the Xbox.
- Confirm the response identifies the Xbox backend and model.
- Verify phone-local chat still works when Xbox is unavailable.

### Phase 3 — Automatic routing and recovery
- Route eligible jobs to Xbox automatically when available.
- Reconnect after temporary network loss and safely retry idempotent requests.
- Queue jobs while Xbox is offline and resume when it returns, subject to the active work window.
- Show accurate status, errors, cancellation, and fallback behavior.

### Phase 4 — Overnight work
- Keep the worker active for a full overnight session on Series X.
- Complete a bounded test queue and recover cleanly from worker suspension/restart/network interruption.
- Confirm no data loss, no unauthorized actions, no uncontrolled network exposure, and no impact to Retail Mode saves or games.

### Phase 5 — Development compute
- Evaluate XCP or another bounded worker protocol for CPU/GPU development workloads.
- Add only after inference integration is stable and independently measured.
- Capri remains the external controller; Xbox executes admitted jobs and returns structured evidence.

## Evidence labels

Every claim must be labelled accurately:
- DOCUMENTED — supported by vendor or project documentation.
- COMMUNITY_REPORTED — reported by a community member, not independently reproduced.
- BUILD_VERIFIED — builds successfully.
- SERIES_X_VERIFIED — actually run and measured on Raven's Series X.
- OVERNIGHT_VERIFIED — sustained overnight behavior demonstrated on that console.

A successful APK build or an API mock does not count as Xbox integration. No request for Raven to test until a working, installable proof of concept is ready and the exact required console steps are clearly stated.
