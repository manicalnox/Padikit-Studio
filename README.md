# Padikit Studio 2.7 beta

Android · Creative Flow B · local projects · no internet permission

## Upgrade safely

Export every needed project with **Save editable project** and verify the .padikit archives outside app storage before replacing an installation. The 2.3.0-beta1 debug build has a different certificate. A signed 2.3.0-beta3 or later from this series can update in ascending order. Keep original archives for older apps. Schema 5 documents can include open paths, multiple physical offsets and print marks.

## Test a sheet

1. Import a transparent sticker pack. Select the image and tap **Detach**. Check the count and green boxes. Adjust the threshold or drag a smaller area if two stickers touch. Apply, then check the hidden original in Layers.
2. Open **Edit points**. Tap a node and choose **Smooth**. Drag the green handles, then try **Break after**, **Join ends** and Undo. The horizontal action row scrolls. Pen only lets fingers navigate while the stylus edits.
3. Under **Offset → Precision offset**, enter 2 mm and add optional distances such as 1, 3. Each distance produces a separate cutting pass. Check the paths before exporting. Point edits turn generated offsets into manual geometry.
4. In **Production → Arrange → Auto nest**, pick a gap and margin. Keep a backup and lock fixed items. Each movable layer is placed independently. A failed fit leaves the sheet unchanged. Undo restores a successful arrangement.
5. Optional experimental print marks reserve three 40 mm corners. Print on plain paper at actual size. Compare against your cutter software before attempting a test cut. The marks print on PDF and PNG only. Leave them off when the receiving software generates its own.

## Build and verification

Install JDK 17, Gradle 8.9, Android SDK 35 and build tools 34.0.0. Set ANDROID_HOME. Run from the repository root.

```sh
gradle :core:test :engines:vector:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

CI builds debug APKs. Commits marked [release] also produce unsigned release APKs for private signing. Keep signing material outside Git. See TEST_REPORT.md for verification and BUG_TRACKER.md for hardware gates.
