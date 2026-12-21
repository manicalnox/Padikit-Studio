# V2.9 verification

- 02ca65b · run 50876340217 passed the data and renderer tests. b0eea3f · run 50876616378 passed the integrated build and existing emulator checks.
- 5ca28bc · run 50877200014 · build 157039104823 passed. Independent local release build and lint succeeded. Local and CI suites each passed 67 tests (37 core, 17 vector, 13 app), zero failures or skips. CI lint 0 errors, 10 warnings including one new Compose parameter naming warning. Tested page and style persistence, undo, fit, line intersection and effective image resolution.
- Release archive checked for ZIP integrity, exact source revision, 16 KB native alignment, application ID com.padikit.studio, code 16, ARM64 and x86_64, no internet permission.
- Android 35 emulator job 157041372054 passed. Checked existing editor, trace, points, detach and undo. Applied Vivid to a test image, checked persisted saturation, confirmed a 19 DPI warning, duplicated a page, saved a checkpoint, opened the second page proof and reopened the project on page 2.
- Physical phone, S Pen, hard-copy PDF dimensions, transparency at bleed edges, large job performance and cutter alignment remain unverified.

# V2.8 verification

- Engine fec484c · run 50658847842 passed. Layout compilation failed on 3054b32. Fixed the height scope on 9e0739c · run 50659336226 passed build and tests. The swipe missed the rounded corner in the emulator test. Adjusted the test coordinates, selected style contrast and bottom gesture clearance in 2d3fbf7.
- Run 50660350418 built debug and release. 63 tests passed (37 core, 17 vector, 9 app), none skipped. Lint 0 errors, 9 warnings. APK verified for ZIP integrity, com.padikit.studio code 15, same certificate as 2.7, arm64 and x86_64, no internet permission. SHA-256 b39ba04eaa4b9089bc0739ffbfc55485b86a51c1f9102f79d88b67aecb936171.
- Android 35 emulator job 156322813927 passed. Checked workspace names, day and night editor, zoom, rotation, cut point smoothing, offset, outline and detection controls, one-region selection and clear, independent path, undo/redo, rotated two-sticker detach and original recovery.
- Hardware still open. Check the pen, large scanned sheets and print dimensions on device. Do not assume cutter compatibility from emulator results.

# V2.3–2.7 verification

| Release | Build commit | GitHub Actions run |
| --- | --- | --- |
| 2.3.0-beta3 | 7790375 | 50618536261 |
| 2.4.0-beta1 | b712687 | 50618630724 |
| 2.5.0-beta1 | 6490d3a | 50618757857 |
| 2.6.0-beta1 | 0155468 | 50619003322 |
| 2.7.0-beta1 | 005589b | 50619266948 |

Each build passed core, vector, app unit tests, debug lint and debug/release assembly. Signed release artifacts checked for archive integrity, certificate, package and version. No internet permission. Physical device and cutter untested.
V2.7 passed 58 tests with none skipped. Lint reported zero errors and nine warnings. Android 35 emulator job 156194234633 passed dashboard, resume, workspace, zoom, offset, point smoothing, undo, day/night, landscape and two-piece detach checks. Physical print accuracy and S Pen remain unverified.

### Signed APK checksums (SHA-256)

```text
11e89394318d58f3bc8f9c2a7905f421c4dbccdcec6d02354bffe9f0998c3f59  Padikit-Studio-2.3.0-beta3.apk
eba97519c03b592767a0c2a0fbe957a7cdd8bc1798275b6c80e2a42416cd8eab  Padikit-Studio-2.4.0-beta1.apk
f7948cabeee9c4b8e84dabbcb9c976a3821a0fc5d4584ced4fccfb7d56630dd0  Padikit-Studio-2.5.0-beta1.apk
349a1f4133890b0f91936f75a4bad4c465738e4913b534d00ec73e13f425a184  Padikit-Studio-2.6.0-beta1.apk
d52f9fcbba63c4bd201555b38fa04e63e20dfe5ce09b18262ce7f2140ea448f3  Padikit-Studio-2.7.0-beta1.apk
```
