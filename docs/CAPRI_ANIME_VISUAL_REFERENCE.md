# Capri anime visual reference — non-negotiable character identity

## Identity lock

The main avatar is **Capri / Project Capricorn from Cyberpunk: Edgerunners 2**. It must visually reproduce the character shown in the anime, not merely borrow the show's cyberpunk palette. This is a character-accuracy requirement, not a loose inspiration.

Capri is not a conventional human anime girl. The anime frames show a highly stylized, angular digital construct:

- A sharply faceted, predominantly black silhouette with long, asymmetric, pointed extensions around the head and shoulders.
- A vivid neon-green mask/face plane, broken into angular geometric sections.
- Two oversized, circular blue/cyan eyes with bright pale centers, each set inside bold black angular eye surrounds. Their scale and placement are central to her recognizability.
- A black lower-face area with a thin, sharp white zig-zag / sawtooth grin. The mouth shape changes with expression but retains its jagged graphic character.
- Strong red/hot-pink shards, spikes, and particle fields around and through the silhouette.
- Thin violet/purple edge accents and glitch-like color separation around black forms.
- Fragmented red and green geometric pieces across the torso and limbs. Her body language is graphic, sharp, and deliberately non-naturalistic.
- Expressions are conveyed through eye shape, eye direction, and the zig-zag mouth; do not substitute ordinary human facial anatomy.

**Do not** make her look like Lucy, a generic blue-haired cyberpunk woman, a realistic human, a cute chibi, or a smooth 3D humanoid. Do not invent hair, skin, clothing, or anatomy that is not present in the reference design. Preserve the original anime proportions, silhouette, color blocking, line work, and graphic effects.

## Reference frames consulted

The following are image references indexed under Capri on the Cyberpunk: Edgerunners 2 image collection. They were inspected to establish the character's actual shape language, mask, eyes, grin, colors, and fragmented silhouette:

- [Capri reference frame 1](https://mudae.net/uploads/3127100/yHv4qwZ~LBAH9KIJh.png)
- [Capri reference frame 2](https://mudae.net/uploads/3127100/etkfvCP~bf712a2ea2bf.png)
- [Capri reference frame 3](https://mudae.net/uploads/3127100/OwjeVmT~59966d2d98c2.png)
- [Capri reference frame 4](https://mudae.net/uploads/3127100/R7oSC-A~f0ccffd94c59.png)
- [Capri reference frame 5](https://mudae.net/uploads/3127100/vc0G63u~758fb27f4a77.png)
- [Capri reference frame 6](https://mudae.net/uploads/3127100/xJrjShr~d258e0ad5370.png)
- [Capri reference frame 7](https://mudae.net/uploads/3127100/xXrfcyV~1197c6834e7c.png)
- [Capri reference frame 8](https://mudae.net/uploads/3127100/LM8J6nc~92745059d63c.png)
- [Capri reference frame 9](https://mudae.net/uploads/3127100/c72yg8_~636d9df9f27a.png)
- [Capri reference frame 10](https://mudae.net/uploads/3127100/FgXYDmP~xGyP7vVio.png)
- [Collection page](https://mudae.net/series/Cyberpunk:%20Edgerunners%202/all-images)

A separate fan implementation documents additional show-derived motion motifs—glitch disassembly/reassembly, sharp pose changes, expressive eye/mouth cut-ins, and a mask-and-eyes reduced state. These are useful animation references, not permission to copy that project's assets or code: [capri-desktop visual behavior notes](https://claudeers.com/capri-desktop).

## Android renderer contract

- The central HUD avatar slot is now a frame-based `CapriAnimeAvatarView`.
- It loads animation frames from `app/src/main/assets/capri/avatar/manifest.json`.
- The manifest maps IDLE, LISTENING, THINKING, SPEAKING, and REACTING to ordered PNG frame sequences.
- A missing state uses the IDLE sequence; missing assets show an explicit asset-not-installed message rather than drawing a false replacement character.
- Frame animation is paused when the view detaches from the window.
- Capri's presentation controller selects the state; the renderer displays the corresponding anime-derived sequence.
- This is renderer infrastructure only. The actual frame art has not yet been added, so a 1:1 on-device appearance is **not yet achieved or verified**.

## Asset rights and provenance

The online frames above are used as visual references in this specification. They are not copied into the app or this repository. Add only image assets the project has permission to use, and keep source/provenance notes alongside the asset pack.


## User-provided adult alternate-look references — 2026-11-03

The user supplied two images in this conversation as direct visual references for their adult/18+ Capri avatar variant. They guide outfit and silhouette direction; they are not production animation assets and are not bundled by this documentation update.

### Maid outfit
- Short black-and-white maid dress with a fitted bodice, white chest panel/apron details, frilled skirt and cuffs, and dramatic puff sleeves.
- Preserve Capri's red/hot-pink hair mass, neon-green face, blue eyes, black lower-face mask, and sharp white grin.
- User requests a strongly stylized fuller 42G-style bust, lifted/gravity-defying supported appearance, rounded fuller butt/hips, thick thighs, and a visible thigh gap.

### Cat outfit
- Cat ears, paw gloves, dark glossy fitted outfit, neon red/green accents, and playful mischievous posing.
- Preserve the same recognizable face, eyes, grin, hair silhouette, and neon shard/particle language.
- Apply the same requested stylized proportions.

### Adult-avatar scope
- This is the user's explicitly adult/18+ Capri variant.
- Outfit and body proportions should be independently configurable in the future avatar rig.
- The requested 42G bust is a stylized proportion target, not an official canon measurement.
- Future optional nudity is a separate adult presentation mode, not part of the current base HUD renderer.
- The uploaded images are recorded as visual references only. Confirm permission/provenance before committing third-party artwork as runtime assets.
- Do not claim the maid/cat artwork, production frame pack, or 1:1 on-device appearance has been implemented.
