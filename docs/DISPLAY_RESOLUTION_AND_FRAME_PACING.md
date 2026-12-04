# Capri high-resolution display and frame pacing

## Design master

The approved portrait HUD is preserved as a 2160 × 3840 SVG vector master at
`docs/ui-sample/capri-home-preview-2160.svg`. It is a 2× coordinate expansion
of the original 1080 × 1920 approved sample; geometry, typography, spacing,
palette, and composition remain proportionally identical.

The 2160p value is a vector design coordinate space, not a requirement to
allocate or render a 2160p bitmap on every device. Android views and vector
drawing are rasterized at the active display's native resolution. This keeps
the HUD crisp on QHD+ phones and 4K external displays without wasting memory on
a giant intermediate bitmap.

## Refresh policy

- Android's animation system is synchronized to display vsync.
- Capri may request a 120 Hz display mode only when the active display reports
  a 120 Hz mode at the exact current physical resolution.
- If no such mode exists, Capri leaves the system-selected mode unchanged.
- No overclocking, kernel tweaks, forced unsupported refresh rate, or hidden
  display-setting modification is performed.
- A 60 Hz panel receives at most 60 unique display frames per second. A 120 Hz
  panel can receive up to 120 when the OS grants the requested mode and the
  device has enough thermal/performance headroom.
- Continuous animation should be limited to visible, subtle HUD effects;
  static elements do not need to redraw continuously.

## Known S10 5G target

Samsung specifies the Galaxy S10 5G panel at 3040 × 1440 QHD+. Its refresh
capability is 60 Hz. The 2160p vector master will scale to that native panel;
it does not make the physical panel 4K or 120 Hz. External 4K displays can
receive the same vector layout at their native output resolution.

## Verification status

Source policy and unit tests are added. Actual display-mode behavior and
frame pacing still require a real device / external display test. The daily
S10 is not used for this verification.
