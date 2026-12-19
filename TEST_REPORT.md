# V2.0.0-beta1 test record
- Initial V2 CI run 50500698517 failed during Gradle root configuration due to HTTP 429 from Maven Central; no compilation result. Added Google-hosted Central mirror and enabled develop Gradle cache writes for retry.
- Pending CI: existing JVM geometry/document/export tests, model tensor/tile/alpha tests, optional-hole and line-snap regression tests, app compilation/lint/APK.
- Pending device: imported model inference, transparency, memory, preview, project recovery and physical cutting. No model inference quality claim.
- RC2 stable-release hardware/signing gates remain open.

# Test report — 1.0.0-rc2
- Foundation first two CI attempts failed at Android SDK setup; explicit SDK package configuration fixed them.
- Foundation CI run 50496452726 green (unit tests, lint and debug APK). No device installation check.
- RC1 CI run 50497749046 green (unit tests, lint and debug APK).
- New RC test sources include canvas, stroke, layer/history, sheet dimensions and cut SVG/DXF, mask dilation/contours, project JSON including schema migration, and PNG density chunk replacement.
- RC2 CI run 50498268767 succeeded (core and vector unit tests, Android JVM tests, lintDebug, assembleDebug); no phone, S Pen or Silhouette Cameo physical test performed.
- Cut contours are sampled from alpha; trace grid displayed in UI, outer boundaries only. PNG pixel resolution and pHYs metadata use selected DPI; PDF page size rounds to whole PDF points. No registration marks generated.
- Signatures are temporary CI debug signatures; save editable project archives before uninstalling/updating between separately signed artifacts. Stable signing and validated print/cut calibration are still required.

## RC2 artifact verification
- Source commit: 32ab48d0d5adf66b07e418afb339ed5925c273ad
- Build: https://github.com/manicalnox/Padikit-Studio/actions/runs/50498268767
- APK artifact ID: 17313589444; archive SHA-256 verified against GitHub.
- APK bytes: 9707473; SHA-256: 795c68aba1d5015d1d43fd94a0e537b095a79dbfd4964b4a46b84dda34a23df5. ZIP verification passed; this is a debug-signed install candidate, not an on-device test.
- Manual checks: docs/DEVICE_TEST.md.
