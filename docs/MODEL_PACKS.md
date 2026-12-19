# Offline enhancement — V2 beta
A real LiteRT CPU interpreter supports user-imported trusted super-resolution .tflite models. There are **no bundled trained models**, no automatic model downloads, and no paid cloud or MCP dependency. Traditional resize and sharpening work without a model.

## Use
1. Import an image in the Enhance workspace; select the unlocked image layer.
2. Tap Enhance. Choose traditional 1x/2x/3x/4x and a sharpening percentage, or Import model.
3. Pick a trusted model file. The app checks the TFL3 magic, file size (up to 64 MB), one fixed NHWC FLOAT32 RGB input [1,H,W,3] and output [1,sH,sW,3], tile widths/heights 16–256 and integer scale s=2/3/4. No dynamic, multiple-output, NCHW, RGBA, quantized input/output or select-op model support is promised.
4. Set the RGB range to match the model's published preprocessing and output contract (0–1 or 0–255). Tap Run model. Inference runs locally with overlapped context tiles and central crop stitching. Alpha is independently interpolated from the original; transparency and physical size are retained. Context cannot eliminate seams from every model.
5. Compare before/after, use the new editable image layer and regenerate any needed cut outline. Original image remains a hidden editable layer. Export PNG via canvas size/DPI or use Quick PNG with the chosen source. A model is not embedded in project archives; rendered results and original assets are.
6. Forget removes the model selection (cached asset is retained), or import a different model. Use trusted/licensed packs only, with compatible tensor shapes, operations and preprocessing. 
7. Reference for obtaining/converting a model: https://blog.tensorflow.org/2020/12/how-to-generate-super-resolution-images-using-tensorflow-lite-on-android.html . Example ESRGAN fixed 50x50 model is a candidate, not tested or bundled by Padikit. Check the model's license and exact tensor contract.

## Boundaries and tests
Full source and destination images must fit memory; model tensor execution is tiled, but final PNG is not tiled out to disk. CPU time and quality depend on model, image and device. Edge-clamped context with 12-pixel maximum padding and output alpha interpolation are tested as pure Kotlin geometry; actual model execution, operator support, image quality, latency and memory peak must be tested on an Android device with a compatible model. Test tiny transparent artwork first, then larger art; verify dimensions, alpha, compare, undo, reopen project and export. A fixed-shape model can still fail due to unsupported operators or memory. No guarantee of professional image restoration.
