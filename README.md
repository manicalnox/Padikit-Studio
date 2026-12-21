# Padikit Studio 2.9 beta

Android · Creative Flow B · local projects · no internet permission

## Upgrade safely

Export every needed project with **Save editable project** and verify the .padikit archives outside app storage before replacing an installation. The 2.3.0-beta1 debug build has a different certificate. A signed 2.3.0-beta3 or later from this series can update in ascending order. Keep original archives for older apps. Schema 5 documents can include open paths, multiple physical offsets and print marks.

## Design and print in 2.9

1. Tap the artboard name to manage pages, insert brand samples, or save and restore local versions. The three dots beside Pan open a quick menu with full screen, print checks and cut playback. Saved versions and the brand kit live on this device. Export the editable project to keep a portable copy of all current pages. Keep a separate V2.8 backup because older builds cannot read schema 6.
2. Select a visible image and choose **Photo**. Choose a preset, adjust strength, then fine-tune brightness, contrast, saturation, warmth and opacity. **Before** shows the saved design. **Apply** records the entire edit in one undo step. Use Enhance for sharpening. A frame changes the silhouette, so trace again after applying one.
3. For text, open **Effects** to set tracking, outline, shadow, glow or a curved baseline. The color swatches control both effect and printed border. Scroll Select actions sideways to copy and paste a style between layers of the same kind. Hold the Layers handle and drag to reorder.
4. In selection mode, tap with two fingers to undo or three to redo. Pinch and drag still transform or navigate. In canvas dimensions, enable **Scale artwork to fit** to center all artwork proportionally. Unlock all layers first.
5. Photo bleed enlarges the entire image frame by up to 5 mm per edge while keeping cut paths fixed. Check coverage on transparent artwork. Use Offset → Live offset → View outline to adjust the distance, then Generate. Precision offset saves named material settings for the gap, border and offset, with no cutter force or speed control.
6. Run **Print check** on each page. It flags page overflow, registration conflicts, low effective image DPI, open paths and intersecting cut lines. It cannot certify cutter compatibility. **Simulate cuts** animates path order without predicting blade speed or timing. A standalone PDF includes every page. PNG, SVG, DXF and print ZIP use only the active page.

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
