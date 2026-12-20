# V2.7 beta
See PROJECT.md for the current source map. Schema 5 stores print marks, open path indices and normalized offset geometry. Historical milestones follow.

# V2.3 priority editing
- Core Precision functions operate on existing schema-3 polygon loops and physical production bounds. MaskComponents returns bounded cropped connected components; TraceStudio maps them to source pixels and transformed placement, keeps source. CutNodeEditor edits local polygon coordinates; no Bézier claim or schema migration.

# V2.2 Creative Flow presentation
- Native CreativeFlowUi primitives and original Design Lab vector icons; core FlowTool defines approved workspace tool sets, independent of rendering. Responsive editor uses same native artboard and document operations in portrait and wide layouts. Existing schema remains unchanged.

# V2.1 evolution
- ProjectLibrary stores atomic independent project records and view state; CreativeDashboard manages browsing, migration and project creation.
- Core Transform handles physical layer-space transforms; renderer and export share transforms.
- Vector TraceMask and MagnetTrace are platform-independent; TraceStudio renders preview and applies sampled contours or detached raster assets.

# Architecture
- app: Kotlin/Compose Android front end and Android-specific storage/rendering/input adapters.
- core: pure JVM document model, presets, layer geometry in mm, bounded undo/redo, basic sheet packing, cut exports and PNG density metadata.
- engines/vector: Kotlin stroke smoothing, sampled Euclidean alpha-mask dilation, closed exterior and opt-in interior tracing. Exact polygon boolean/offset processing remains planned.
- LocalEnhancer: LiteRT CPU via fixed RGB FLOAT32 models, bounded tile geometry in core, independent alpha and original-preserving generated assets; full output still memory-bound. No network or bundled model.
- Future engines as actual implementations land: raster, typography, cutting, layout, AI, export. Keep Android dependencies out of pure geometry and model code.
- Use physical millimeters (double precision) as canonical print geometry, pixels for digital inputs; convert with declared DPI and make rounding explicit. Keep artwork transform, cut geometry and viewport transform independent.
- Project schema: versioned manifest + content-addressed source assets + layers/objects/artboards; save via atomic temp-and-replace and test migrations before release. Schema 2 JSON in atomic active workspace file; original assets are content-addressed, project ZIP archives retain references and verify hashes. Schema 1 migration tested. History is session-only; multi-project browsing and revision management planned.
- CPU/GPU workers for expensive jobs, cancellation, budgets, preview/full-res separation, tiled processing with explicit limits; no silent quality reduction.
- Native stylus input must be tested on S26 Ultra; pressure affects drawing brushes, not physical cut thickness.
- CI: JDK17, Gradle8.9, AGP8.7.3, Kotlin2.0.21, Compose, SDK35/min26. No persistent signing in Git.
- Security: no broad storage permission; use system document picker when implemented; validate imported archives, fonts and images, reject traversal and oversized allocations. No arbitrary code execution/model downloads by default.
