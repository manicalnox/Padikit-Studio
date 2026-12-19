# Padikit-Studio
Native, offline-first Android graphic design and precision sticker production suite for the Samsung S26 Ultra and Silhouette Cameo 4.

**0.0.1 — repository foundation, not the V0.1 functional prototype.** The starter app offers five workspace choices, light/dark appearance, preset/custom dimensions, a blank proportional canvas preview and persisted settings. The core includes dimensional validation and a small unconnected stroke-smoothing primitive. No actual sticker editing or export is claimed yet.

## Build
Install JDK 17, Gradle 8.9, Android SDK platform 35 and build tools 34.0.0. Set ANDROID_HOME or configure Android Studio's SDK location. Sync the root project in Android Studio, or run:
```sh
gradle :core:test :engines:vector:test :app:lintDebug :app:assembleDebug
```
The CI workflow installs Gradle explicitly; a Gradle wrapper is not included yet. Generate a verified wrapper in the next build-ready environment. APK location: app/build/outputs/apk/debug/. This bootstrap is not compiled locally; see TEST_REPORT.md.

GitHub Actions builds a debug artifact on main/develop pushes, pull requests and manual runs. Debug APK signing is temporary and CI runner keys may change. Do not distribute a production release until a persistent, privately stored signing key and upgrade/migration tests are established. Never place signing secrets in Git.

## Development
Read MASTER_PLAN.md, ARCHITECTURE.md, ROADMAP.md, PROGRESS.md, BUG_TRACKER.md, CHANGELOG.md and TEST_REPORT.md before changes. See AGENTS.md for the repeatable Proceed workflow.
