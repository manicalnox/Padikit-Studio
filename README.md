# Padikit-Studio
Native, offline-first Android graphic design and precision sticker production suite for the Samsung S26 Ultra and Silhouette Cameo 4.

**0.0.2 — editor foundation.** Create and edit rectangle/ellipse layers, adjust physical dimensions, move, reorder, lock, hide, delete, undo/redo and autosave the active workspace. All five modes share the basic editor. Image/text import, S Pen precision, cutting and exports remain planned for the functional prototype.

## Build
Install JDK 17, Gradle 8.9, Android SDK platform 35 and build tools 34.0.0. Set ANDROID_HOME or configure Android Studio's SDK location. Sync the root project in Android Studio, or run:
```sh
gradle :core:test :engines:vector:test :app:lintDebug :app:assembleDebug
```
The CI workflow installs Gradle explicitly; a Gradle wrapper is not included yet. Generate a verified wrapper in the next build-ready environment. APK location: app/build/outputs/apk/debug/. Local compilation is unavailable; see TEST_REPORT.md and GitHub Actions for evidence.

GitHub Actions builds a debug artifact on main/develop pushes, pull requests and manual runs. Debug APK signing is temporary and CI runner keys may change. Do not distribute a production release until a persistent, privately stored signing key and upgrade/migration tests are established. Never place signing secrets in Git.

## Development
Read MASTER_PLAN.md, ARCHITECTURE.md, ROADMAP.md, PROGRESS.md, BUG_TRACKER.md, CHANGELOG.md and TEST_REPORT.md before changes. See AGENTS.md for the repeatable Proceed workflow.
