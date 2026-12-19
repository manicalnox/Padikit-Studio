# Changelog
## 2.0.0-beta1 — 2026-12-19
- Local imported LiteRT FLOAT32 RGB super-resolution model execution, overlapped tiles, edge alpha handling and progress. No bundled trained models.
- Traditional 1/2/3/4x enlargement with sharpening; compare preview and non-destructive enhanced layers.
- Optional sampled internal cut holes and straight/45-degree line correction.
- APK targets arm64 and x86_64 native runtimes. CI passed after Maven mirror retry; APK verified. Device and model inference verification pending.

## 1.0.0-rc2 — 2026-12-19
- Manual cut contours, ARGB border colors, reusable font library, personal canvas sizes, reversible near-white knockout, PNG density metadata.
- RC1 and RC2 CI passed; RC2 APK downloaded and archive integrity verified.

## 1.0.0-rc1 — 2026-12-19
- Shared artwork, text, fonts, freehand drawing, contour tracing, cut path exports, sheet copy arrangement, project archives, and resampling.
- Baseline CI verified; RC compilation, device and cutter testing pending.

## 0.0.2 — 2026-12-19
- Set up Android SDK in CI and specify required packages to avoid obsolete tools package.
- Added physical-unit shape document, layer controls, selection and dragging, exact geometry, undo/redo, versioned workspace autosave and tests.
- Device testing and compilation pending.

## 0.0.1 — 2026-12-19
- Initialized modular Kotlin/Compose source, core canvas dimensions/presets, workspace selector, themes and persistent canvas settings.
- Added standalone smoothing primitive and unit tests.
- Added debug build GitHub Actions workflow and development records.
- No APK verification or actual production editing features yet.
