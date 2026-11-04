# Capri anime avatar assets

This directory is the runtime asset slot for Capri's **actual Cyberpunk: Edgerunners 2 appearance**.

The Android renderer reads `manifest.json` and cycles the listed PNG frames for each presentation state and appearance mode. Place frame images in `frames/` and list their paths relative to this directory.

## Manifest version 2

Version 2 separates each appearance so Capri never displays the wrong outfit as a fallback:

```json
{
  "version": 2,
  "states": {
    "IDLE": ["frames/normal_idle_01.png", "frames/normal_idle_02.png"],
    "LISTENING": ["frames/normal_listening.png"],
    "THINKING": ["frames/normal_thinking.png"],
    "SPEAKING": ["frames/normal_speaking.png"],
    "REACTING": ["frames/normal_reacting.png"]
  },
  "modes": {
    "NORMAL": {},
    "MAID": {
      "IDLE": ["frames/maid_idle_01.png"],
      "SPEAKING": ["frames/maid_speaking.png"]
    },
    "CAT": {
      "IDLE": ["frames/cat_idle_01.png"]
    },
    "NSFW": {
      "IDLE": ["frames/nsfw_idle_01.png"]
    }
  }
}
```

The top-level `states` object is the NORMAL/base set. A mode can supply its own state frames under `modes`. A missing state may fall back to that mode's own IDLE frames. A missing non-NORMAL mode does **not** fall back to NORMAL; the renderer displays an explicit "`MODE ART NOT INSTALLED`" state instead.

Version 1 manifests remain supported as NORMAL-only assets.

## Character and asset requirements

Use transparent PNG character cut-outs or full-frame anime stills with consistent framing. Keep Capri's original silhouette, mask, eye geometry, colors, and sharp fragmented edges. Do not redraw Capri as a conventional human girl, replace her with Lucy, or invent a different face/body.

Only add image assets that the project has permission to use. Online reference links and the visual specification are recorded in `docs/CAPRI_ANIME_VISUAL_REFERENCE.md`; the reference images themselves are not copied into this repository.

## Adult outfit organization

When authorized art assets and the layered rig are ready, keep outfit assets in separate folders so changing clothes does not require replacing Capri's face or identity layers:

- `outfits/maid/` — short black-and-white maid dress, apron, frills, puff sleeves.
- `outfits/cat/` — cat ears, paw gloves, dark fitted outfit and neon accents.
- `body/` — body-shape layers/rig data for the user's adult Capri variant.
- `expressions/` — eye, mask and grin expression layers shared across outfits.

The current frame renderer consumes complete per-mode state sequences. The outfit folders above are a future layered 2D/2.5D rig convention, not directories that the app currently loads.

The adult appearance settings are represented by `CapriAvatarCustomization` and `CapriAvatarBodyStyle`. These are configuration models only; they are not yet connected to a layered body rig or editable proportion controls.
