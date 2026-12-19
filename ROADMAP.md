# Roadmap and release gates
## 0.0.1 Repository foundation
Modular builds, core canvas model, starter UI, sample smoothing, tests, CI, requirements. Gate: actual green CI build and install check; not a production-ready editor.
## 0.1 Functional prototype
Shared document model, editable artboards, image import, object selection/transforms, layers, local projects, history, real text and font import, stylus drawing/stabilization, basic alpha contour/2–3 mm offsets, PNG/SVG/DXF/PDF and basic rectangle sheet arrangement. Gate: repeatable import→edit→offset→export workflow on phone and physical print/cut checks; if items missing, document status rather than implying completion.
## 0.2 Precision
Node/Bézier editing, line correction, path repair, boolean operations, true dimensional offsets with hole/merge handling, pen gestures and hardware profiling.
## 0.3 Creative
Templates, rich typography, font management/license manifest, shapes/effects, frames, front/back projects, custom presets and multi-artboard.
## 0.4 Production
Sheet packing/nesting, layer-aware paths, bleed/margins, accurate PDF and DXF/SVG, tiled render, export queues, QA.
## 1.0 Stable
Device regression, projects survive updates, persistent release signing, calibrated Cameo output, usable error/recovery UX. No release without evidence.
## 2.x Advanced
Optional offline AI modules, upscaling/background removal, smart bleed, macros, true-shape nesting, advanced export and color management.
## Later
MCP/Nico Connect, server rendering, potential direct Cameo control only after verified feasibility.
