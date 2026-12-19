# Progress — 1.0.0-rc1
| Feature | Status |
|---|---|
| GitHub access / build setup | Verified; foundation CI run 50496452726 green |
| Five shared workspaces, day/night, social/print sizes, physical layer editing | Implemented |
| Shapes, image import (originals retained, EXIF orientation), editable text, custom fonts | Implemented in source |
| Freehand drawing, stylus-only mode, smoothing | Implemented in source; hardware test required |
| Alpha trace, 0/2/3 mm and custom exterior offsets, cut preview | Implemented in source; sampled contour, inside holes ignored |
| Copy grid layout (margin and gap), layer controls, history, autosave | Implemented in source |
| ZIP project save/open with asset hashes, schema migration | Implemented in source |
| PNG / PDF artwork, SVG / DXF cut path, print+cut ZIP | Implemented in source; device and Cameo validation pending |
| 2x/4x filtered image resampling | Implemented in source; not AI |
| Advanced Bézier editing, boolean geometry, true-shape nesting, bleed, custom-font library, advanced typography, high-end color/export | Pending |
| AI models, direct Cameo, MCP | Deferred |
Next: confirm RC compile and tests, device import/edit/export/print-cut smoke test, signing continuity, then stable release.
