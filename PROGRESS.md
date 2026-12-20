## 2.7.0-beta1
Production > Arrange. Nested layouts are one undo step. Toggle print marks off for normal exports.

## 2.6.0-beta1
Quick and precision offsets share JTS. Version 5 stores source geometry, distances and printable ring count.

## 2.5.0-beta1
Schema 5 records open paths. Closed files still use 3 or 4. SVG and DXF preserve open endpoints.

## 2.4.0-beta1
Trace output controls moved above filters. Mask calculation runs in the background.

## 2.3.0-beta3
Audit completed against 9850362. Preserve existing canvas, layer and alignment controls.

# 2.3.0-beta1 checkpoint
- Priority source changes implemented; CI 50527448352 passed, APK verified and saved. Phone and cutter validation pending. Remaining milestones in UPDATE.md.

# Progress — 2.2.0-beta1
- User requested the actual Creative Flow B visual direction; rebuilt Compose dashboard/editor using the existing browser prototype as reference. Mode-specific trays, bottom navigation, responsive wide layout and contextual panel.
- Core regression checks and native emulator screenshot workflow added; build passed in CI 50521845444; debug APK delivered. Both emulator attempts were blocked during setup before app launch; native visual test remains open (manual workflow). Physical device and cutter checks remain pending.

# Progress — 2.1.0-beta1
- Creative Flow dashboard and editor UI; local per-project autosave, latest project resume, folders/favorites/archives, migration, templates, transforms, touch navigation and Trace Studio implemented in source.
- Build/test verification passed (CI 50519887528); debug APK provided for phone testing. See docs/V2.1_TEST.md for acceptance checks.
- Pending: full vector node editor, advanced typography/templates, calibrated print/cut, professional nesting, device testing, persistent signing.

# Progress — 2.0.0-beta1
- User approved proceeding to V2 after reviewing the proposed release roadmap. This is a beta branch update, not a claim that V1 stable hardware validation completed.
- On-device custom .tflite model execution, traditional sharpen/resize, layer comparison, hole tracing and straight/snap correction implemented; CI run 50501178065 green, APK archive and binaries verified and APK provided for device testing.
- Remaining: compatible model selection and phone testing, persistent signing, measured Cameo validation; exact vector/Bézier, true nesting, templates, font packs, tiled final export and MCP still planned.

# Progress — 1.0.0-rc2
| Feature | Status |
|---|---|
| GitHub access / build setup | Verified; foundation CI run 50496452726 RC1 run 50497749046 and RC2 run 50498268767 green |
| Five shared workspaces, day/night, social/print sizes, saved personal sizes, physical layer editing | Implemented |
| Shapes, image import (originals retained, EXIF orientation), editable text, system font choices and reusable custom fonts | Implemented in source |
| Freehand drawing, stylus-only mode, smoothing | Implemented in source; hardware test required |
| Alpha trace, 0/2/3 mm and custom exterior offsets, cut preview and hand-drawn closed cut paths | Implemented in source; sampled contour, inside holes ignored |
| Copy grid layout (margin and gap), layer controls, history, autosave | Implemented in source |
| ZIP project save/open with asset hashes, schema migration | Implemented in source |
| PNG with print-density metadata / PDF artwork, SVG / DXF cut path, print+cut ZIP | Implemented in source; device and Cameo validation pending |
| Reversible near-white removal, 2x/4x filtered image resampling | Implemented in source; not AI |
| Advanced Bézier editing, boolean geometry, true-shape nesting, bleed, custom-font library, advanced typography, high-end color/export | Pending |
| AI models, direct Cameo, MCP | Deferred |
Next: RC2 APK generated and archive verified; device import/edit/export/print-cut smoke test, signing continuity, then stable release.
