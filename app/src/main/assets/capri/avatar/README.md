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
