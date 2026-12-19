# Test report — 1.0.0-rc2
- Foundation first two CI attempts failed at Android SDK setup; explicit SDK package configuration fixed them.
- Foundation CI run 50496452726 green (unit tests, lint and debug APK). No device installation check.
- RC1 CI run 50497749046 green (unit tests, lint and debug APK).
- New RC test sources include canvas, stroke, layer/history, sheet dimensions and cut SVG/DXF, mask dilation/contours, project JSON including schema migration, and PNG density chunk replacement.
- RC2 compilation/test result pending; no phone, S Pen or Silhouette Cameo physical test performed.
- Cut contours are sampled from alpha; trace grid displayed in UI, outer boundaries only. PNG pixel resolution and pHYs metadata use selected DPI; PDF page size rounds to whole PDF points. No registration marks generated.
- Signatures are temporary CI debug signatures; save editable project archives before uninstalling/updating between separately signed artifacts. Stable signing and validated print/cut calibration are still required.
