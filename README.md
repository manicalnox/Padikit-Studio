# Padikit Studio 2.8 beta

Android · Creative Flow B · local projects · no internet permission

## Upgrade safely

Export every needed project with **Save editable project** and verify the .padikit archives outside app storage before replacing an installation. The 2.3.0-beta1 debug build has a different certificate. A signed 2.3.0-beta3 or later from this series can update in ascending order. Keep original archives for older apps. Schema 5 documents can include open paths, multiple physical offsets and print marks.

## Trace Studio

Canva and Cameo are workspace labels. Padikit Studio remains a standalone offline app. Project files still use CREATIVE and STUDIO.

1. Select artwork in Cameo or Hybrid and open **Trace**. In Canva, use Select → Trace. Tap **Select area**, drag a rectangle, then switch between Solid fill and Outline. Clear restores the full image. Pinch to zoom or tap Fit. In Pen only, use the stylus to select and fingers to move the enlarged view.
2. Under Detection, use Auto for most images, Alpha for transparent artwork, Tone on white or Color to sample a color. Despeckle removes small components. Filters control sample scale, smoothing, edge band and post-trace offset and curves. The preview shows the mask before those final curve and offset adjustments.
3. **Trace** includes inner cuts. **Outer edge** skips enclosed details. Enable Independent cut layer to move the result separately. Properties → Separate cut contours releases individual loops. Check for duplicate passes if the original already has cuts.
4. **Detach** defaults to separate stickers. Green boxes show crops. Keep enclosed details preserves interior pixels inside a closed boundary. Turn off Separate stickers to keep a single image. The hidden original stays in Layers. Undo and Redo affect the complete operation.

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
