# Capri anime avatar assets

This directory is the runtime asset slot for Capri's **actual Cyberpunk: Edgerunners 2 appearance**.

The Android renderer reads `manifest.json` and cycles the listed PNG frames for each presentation state. Place frame images in `frames/` and list their paths relative to this directory, for example:

```json
{
  "version": 1,
  "states": {
    "IDLE": ["frames/idle_01.png", "frames/idle_02.png"],
    "LISTENING": ["frames/listening_01.png"],
    "THINKING": ["frames/thinking_01.png"],
    "SPEAKING": ["frames/speaking_01.png"],
    "REACTING": ["frames/reacting_01.png", "frames/reacting_02.png"]
  }
}
```

Use transparent PNG character cut-outs or full-frame anime stills with consistent framing. Keep the original silhouette, mask, eye geometry, colors, and sharp fragmented edges. Do not redraw Capri as a conventional human girl, replace her with Lucy, or invent a different face/body. The renderer uses the IDLE sequence as a fallback when a specific state has no frames.

Only add image assets that the project has permission to use. Online reference links and the visual specification are recorded in `docs/CAPRI_ANIME_VISUAL_REFERENCE.md`; the reference images themselves are not copied into this repository.


## Adult outfit organization (planned asset-pack layout)

When authorized art assets and the layered rig are ready, keep outfit assets in separate folders so changing clothes does not require replacing Capri's face or identity layers:

- `outfits/maid/` — short black-and-white maid dress, apron, frills, puff sleeves.
- `outfits/cat/` — cat ears, paw gloves, dark fitted outfit and neon accents.
- `body/` — body-shape layers/rig data for the user's adult Capri variant.
- `expressions/` — eye, mask and grin expression layers shared across outfits.

The current renderer consumes state frame sequences only. The outfit folders above are a future 2D/2.5D rig convention, not directories that the app currently loads.

The adult appearance settings are represented by `CapriAvatarCustomization` and `CapriAvatarBodyStyle`. These are configuration models only; they are not yet connected to a visual rig or settings UI.
