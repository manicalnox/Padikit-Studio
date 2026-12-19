# Padikit Studio 2.1 Creative Flow beta
Native Android project workspace, design, trace and physical print/cut tools. See [device acceptance checklist](docs/V2.1_TEST.md). This beta requires hardware testing.

# Padikit-Studio
Native, offline-first Android graphic design and precision sticker production suite for the Samsung S26 Ultra and Silhouette Cameo 4.

**2.0.0-beta1 — enhancement beta (V1 stability gates pending).** Offline sticker workflow: create canvas, import transparent artwork/fonts, create shapes/text, draw freehand with stylus-only mode, select and edit layers, generate sampled exterior offsets or hand-drawn cut contours, arrange copies, and export PNG/PDF artwork plus SVG/DXF cutting paths. Save and open editable .padikit archives. Reusable custom fonts, personal size presets, near-white removal and traditional 2x/4x resampling is available in Enhance mode. Enhance mode adds locally imported trusted TFLite models, sharpening, before/after, and original-preserving layers; see docs/MODEL_PACKS.md. Optional interior hole contours and straight-line/45-degree correction added. Precision node tools and true-shape nesting remain planned. See TEST_REPORT.md before production printing.

## Build
Install JDK 17, Gradle 8.9, Android SDK platform 35 and build tools 34.0.0. Set ANDROID_HOME or configure Android Studio's SDK location. Sync the root project in Android Studio, or run:
```sh
gradle :core:test :engines:vector:test :app:lintDebug :app:assembleDebug
```
The CI workflow installs Gradle explicitly; a Gradle wrapper is not included yet. Generate a verified wrapper in the next build-ready environment. APK location: app/build/outputs/apk/debug/. Local compilation is unavailable; see TEST_REPORT.md and GitHub Actions for evidence.

GitHub Actions builds a debug artifact on main/develop pushes, pull requests and manual runs. Debug APK signing is temporary and CI runner keys may change. Do not distribute a production release until a persistent, privately stored signing key and upgrade/migration tests are established. Never place signing secrets in Git.

## Development
Read MASTER_PLAN.md, ARCHITECTURE.md, ROADMAP.md, PROGRESS.md, BUG_TRACKER.md, CHANGELOG.md and TEST_REPORT.md before changes. See AGENTS.md for the repeatable Proceed workflow.
