# V1.0.0-rc2 device smoke test
Install the debug APK from the linked workflow. If upgrading a separately debug-signed build, export .padikit projects before uninstalling; signatures may differ. This is a release candidate, not a calibrated production release.

1. Open the app on the Samsung S26 Ultra. Switch Day/Night and all five workspaces. Create 86 × 54 mm at 300 DPI; confirm 1016 × 638 px.
2. Import a transparent PNG and check its orientation. Import a TTF or OTF into editable text; reuse it from the Fonts list. Draw with S Pen and stylus-only mode.
3. Generate a 2 mm outline on a centered transparent sticker; preview the white border and red cut guide. Try manual cut drawing, 3 mm, undo/redo, and layer lock/hide.
4. Arrange selected sticker on A4 at 5 mm margin and 3 mm gap. Export Print + Cut ZIP and inspect the PNG, PDF, SVG and DXF. PDF page dimensions are rounded to whole points. Print at 100% (actual size). Verify measured sticker and contour dimensions, and use Silhouette Studio's own registration assistance and alignment. Do not send unverified cutting paths directly to the machine.
5. Save editable project, reopen it, and restart the app. Verify layers, imported assets, custom presets and cut paths are intact. Undo/redo is session-only.
6. Report layout issues, crashes, missing assets, differences in measured dimensions, and SVG/DXF import issues. Device and cutter verification plus persistent signing are required before the stable production release.
