# V2.9 validation
- Corrected double masking of split artwork and retention of inactive pages during sheet layout. Version snapshots and brand samples are local only.
- Check large multi-page project save latency and PDF memory on hardware. Frame bleed scales the photo and may leave transparent gaps. Simulation follows stored paths only. Print one sheet at actual size before production.

# Open validation
- V2.8 limits split preview to 80 regions and 4 million total crop cells. Thin gaps may close at low scale. Check high-resolution scans and pen input on device.
- Verify installation, local archive migration and S Pen behavior on the target phone. Old debug signatures differ.
- Test printed registration and dimensions on actual paper. No Cameo certification or direct machine control.
- Check memory and latency with large masks and many offsets. Nesting uses a finite candidate search and may miss a feasible placement. Ungroup movable layers first.
- Separate touching stickers manually by trace area. Simplify converts the selected contour to lines. Join closes the same contour. Editing points freezes an offset stack as manual geometry.
- Font availability depends on the device. The optional enhancement model still needs device testing.
