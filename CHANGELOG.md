## 2.9.0-beta1
Add non-destructive photo and text styles, copy style, opacity, layer drag, undo gestures, brand samples, manual local versions, proportional page fit and multi-page PDF. Add frame bleed, debounced live offset, print checks, path playback, quick menu and recent tools. Preserve older single-page files and workspace IDs.

## 2.8.0-beta1
Creative → Canva and Studio → Cameo. Trace in Cameo and Hybrid adds outline preview, pen selection, pinch navigation, enclosed detail preservation and independent cut layers. Separate contours now have individual bounds.

## 2.7.0-beta1
Auto nest visible layers with quarter turns, spacing and fixed obstacles. Optional registration targets on PNG and PDF with reserved corner zones.

## 2.6.0-beta1
Generate multiple exterior and inset contours from one normalized source. Regenerate physical offsets at resize commit. Hand-edited paths scale with artwork.

## 2.5.0-beta1
Break and rejoin contour ends, simplify a selected contour to lines, and use the S Pen for edits while fingers navigate.

## 2.4.0-beta1
Preview each detached crop, count stickers and reuse the preview mask. Split pieces leave the original group.

## 2.3.0-beta3
Search offline fonts and preview six additional variants with the artwork typeface resolver.

# 2.3.0-beta1 — Priority editing
- Separate connected artwork into cropped image layers with cut paths; retained source. Edit polygon nodes with selection, drag, insert/delete, fit, zoom/pan and local undo. Added layer ordering, page alignment/nudges, viewport clipping, visible pan/quick delete and additional device-font choices.
- Full precision roadmap pending.

# 2.2.0-beta1 — Creative Flow visual correction
- Rebuilt the native dashboard and editor from the selected B prototype: original line icons, exact palette, gradient create card, project grid, bottom navigation, pill modes, floating icon toolbar, shadowed paper and animated/collapsible contextual inspector.
- Five workspaces have distinct tool trays; all existing tools accessible via More. Wide screens use side rail and inspector.
- Day/night palette now applied across system bars, editor and home. Existing project format unchanged.

# 2.1.0-beta1 — Creative Flow
- Added project dashboard with persistent separate documents, browse/search/favorite/folder/archive/duplicate and new-size presets.
- Added rotate/flip/opacity/aspect lock, two-finger transforms, canvas pan/zoom and rotated SVG/DXF geometry.
- Added sampled trace studio: live mask, box, alpha/tone/color, tolerance, connected color, filters, resolution, outer/all contours, detach, magnetic anchors, compound separation and simplification.
- Document schema 3 remains backwards-readable from older project schemas.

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
