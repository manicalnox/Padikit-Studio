# Padikit Studio

Offline Android app in Kotlin and Compose. Five Creative Flow B workspaces. Canva and Cameo display the stored CREATIVE and STUDIO modes. Beta work goes to develop. Keep main for approved stable releases.

- MainActivity coordinates commands. Artboard handles viewport and gestures. PrecisionControls and EditorControls expose contextual tools.
- TraceStudio uses engines/vector. TracePaths creates transparent cut-only layers. CutNodeEditor edits core CutOutline. Curves and Precision keep control vectors and open paths.
- VectorGeometry uses JTS. OffsetStack retains normalized source geometry. Nesting handles placement and Registration reserves corners.
- DocumentCodec reads schemas 1–6. ProjectLibrary autosaves locally. AssetStore writes .padikit archives. StudioRenderer prints artwork and registration marks. CutExport handles SVG and DXF independently.

- Design.kt handles looks, page order, fit and print checks. Active page stays in StudioDocument.layers. Others hold flat single sheets. Keep archived assets across all pages. PDF prints all pages except inside a single-page cut ZIP.
- DesignTools hosts photo and text proofs, cut playback, live offset, local brand kit and versions. Enhance provides sharpening.
