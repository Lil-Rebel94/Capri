# Capri anime avatar assets

This is the runtime asset slot for Capri's actual Cyberpunk: Edgerunners 2 appearance.

## Temporary portrait drop spots

You can add the four temporary images directly to these folders:

| Appearance | Folder | Exact filename |
|---|---|---|
| Normal | `portraits/normal/` | `normal.png` |
| Maid | `portraits/maid/` | `maid.png` |
| Cat | `portraits/cat/` | `cat.png` |
| NSFW | `portraits/nsfw/` | `nsfw.png` |

The Android image decoder accepts PNG, JPEG, and WebP image data. Keep the exact filenames shown above; the file extension in the manifest is only a path label, while Android detects the actual image format from its contents. The app already points to these four locations, so adding a correctly named image does not require editing the manifest.

Each folder contains its own short README with the same instructions. The portrait is fitted inside Capri's avatar window without stretching. Both the main avatar and secondary portrait/status window use the selected appearance mode.

These are temporary still images. When animated frames are added, the renderer uses that mode's animation frames and falls back to its own portrait if a particular state has no frame. A missing outfit never displays another mode's image.

## Animated frame packs (later)

The Android renderer also supports manifest version 2 frame sequences:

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
    "NORMAL": {"portrait": "portraits/normal/normal.png"},
    "MAID": {
      "portrait": "portraits/maid/maid.png",
      "IDLE": ["frames/maid_idle_01.png"]
    },
    "CAT": {"portrait": "portraits/cat/cat.png"},
    "NSFW": {"portrait": "portraits/nsfw/nsfw.png"}
  }
}
```

The top-level `states` object is the NORMAL/base set. Each mode can supply its own state frames. Missing states fall back to that mode's own IDLE frames, then to that mode's temporary portrait.

Version 1 manifests remain supported as NORMAL-only frame assets.

## Character and asset requirements

Keep Capri's original angular silhouette, neon-green mask, oversized blue/cyan eyes, black lower face, sharp grin, red/hot-pink fragments, and violet glitch accents. Do not redraw her as a conventional human anime girl, replace her with Lucy, or invent a different face/body.

Only add images you have permission to use. Online reference links and visual specifications are recorded in `docs/CAPRI_ANIME_VISUAL_REFERENCE.md`; those remote reference images are not automatically bundled in this repository.

## Later layered rig

When the layered 2D/2.5D rig is ready, outfit assets can be separated so changing clothes does not replace Capri's face or identity layers:

- `outfits/maid/` — maid outfit layers.
- `outfits/cat/` — cat ears, paw gloves, outfit layers.
- `body/` — body-shape layers/rig data for the adult Capri variant.
- `expressions/` — eye, mask and grin expression layers shared across outfits.

The current renderer loads complete frame sequences and one fallback portrait per mode. The folders above are a future layered-rig convention, not directories the app currently loads.
