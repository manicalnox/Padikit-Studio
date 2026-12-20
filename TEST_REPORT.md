## 2.7.0-beta1
Added corner, lock, gap, rotation, interlocking, persistence, SVG and DXF checks. Visual workflow requested.

## 2.6.0-beta1
Added resize, multilayer export and reload assertions. CI pending.

## 2.5.0-beta1
Added open path export, simplification and curve persistence regressions. CI pending.

## 2.4.0-beta1
Added opaque and transparent two-sticker tests. CI pending.

## 2.3.0-beta3
Baseline CI 50529783490 passed. New build pending.

# 2.3.0-beta1
- Added core tests for layer ordering, locked layers, rotation-aware placement, polygon point insert/move/delete and undo; vector component crop/hole/diagonal tests. CI run 50527448352 succeeded on build commit 3e249b08f3b802a2e9b971f2affbd581acb47403: core/vector/app unit tests, lintDebug, assembleDebug. Artifact 17325856222 SHA-256 verified, APK ZIP integrity/manifest/dex/ARM64 checked. APK SHA-256 6413d839c497d2e820185bfdd78ce8caead910d0d6ffa17aa153ab0c7ee6bed8. No device test performed.

# 2.2.0-beta1
- Added regression checks for all approved mode tool mappings and a disposable Android emulator smoke/screenshot job. Initial CI 50521512371 failed on a nested Compose constraints receiver; corrected explicit captured panel height. Retry build job 155888744442 (run 50521845444) passed all unit tests, lintDebug and assembleDebug. APK archive digest and APK ZIP integrity verified; ARM64 present. APK SHA-256 09f79b95d55a387a6d21c989b758d7ab6187d2ccd5239cf657f35088acc34ff6. Visual smoke job 155889444278 failed before app installation: emulator executable was not on PATH. Corrected SDK executable path; retry 50522644987 build succeeded, but visual job 155891830910 failed before APK installation: unknown AVD name. Set explicit shared AVD/user directories and made visual smoke optional through workflow_dispatch. This last environment fix is unverified. No emulator screen was captured and no on-device UI pass claimed.
- No device, S Pen, or cutter validation yet.

# 2.1.0-beta1
- New regression tests: transformed hit/bounds/gesture geometry, schema 3 compatibility, project persistence codec, trace masks and magnetic connections.
- GitHub Actions run 50519887528 succeeded: core/vector unit tests, Android unit tests, lintDebug, assembleDebug. APK ZIP digest and embedded archive verified; ARM64 binaries present. APK SHA-256: 5b8d0101706f81853c52b42d2474dbc9b7596969b818fe99a6dc0dd7391e7280. Device and Cameo tests not run.

# V2.0.0-beta1 test record
- Initial V2 CI run 50500698517 failed during Gradle root configuration due to HTTP 429 from Maven Central; no compilation result. Added Google-hosted Central mirror and enabled develop Gradle cache writes for retry.
- Retry CI run 50501178065 passed :core:test, :engines:vector:test, :app:testDebugUnitTest, :app:lintDebug and :app:assembleDebug. Build source e0cef942538b71accb9c31e528875036c08e50f6. New model tensor/tile/alpha, hole and line-snap tests included. No runtime inference test.
- Artifact 17315605081 verified against GitHub SHA-256 5fd09cbcf384811ec46603c4878ff594702e7b5481e147a2332c504eeb69943f. APK 20,141,154 bytes, SHA-256 fa6af9dd82f73f1ed9e1df8a4b6300c59111393809025cdd7001f9bf90c51555. ZIP integrity, manifest/dex and both ARM64/x86-64 LiteRT JNI binaries verified; ELF LOAD segments aligned to 16 KiB. No on-device install confirmed.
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
