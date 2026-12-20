## 2.7.0-beta1
Heuristic placement cannot guarantee optimal packing. Registration layout is experimental. Validate using a physical sheet before production.

## 2.6.0-beta1
Editing points freezes generated offsets as manual paths. Avoid repeated complex resizes on low-memory devices.

## 2.5.0-beta1
Verify stylus and palm input on device. Simplification converts the chosen contour to lines. Join reconnects the same contour.

## 2.4.0-beta1
Touching stickers share a mask. Use area selection to isolate them.

## 2.3.0-beta3
Android may substitute a device font. Check previews on Samsung.

# 2.3.0-beta1 validation
- Verify split on transparent sticker packs and opaque tone/color masks, rotated/flipped source, point editing, zoom clipping, layer order, device fonts and undo on actual phone. Existing signing and hardware blockers remain. Node curves/boolean geometry not yet implemented.

# 2.2 visual acceptance
- B visual mismatch addressed in native source; build passed but native screenshots/visual verification pending user or manual emulator review. CI emulator setup blocked by missing executable PATH then unrecognized AVD; explicit AVD path fix not yet validated.
- Debug signing and physical Cameo/S Pen validation remain open. Existing data schema unchanged.

# 2.1 beta acceptance
- Open: device gestures, project migration and persistence, memory on large documents, actual Cameo physical alignment.
- Trace filters and magnet are sampled approximations; exact vector editing remains a future gate.
- Debug signing continuity is not guaranteed; back up projects before replacing installations.

# Bugs and blockers
| ID | Priority | Status | Description |
|---|---|---|---|
| B-001 | Blocker | Resolved | GitHub write access. |
| B-002 | Blocker | Resolved | SDK package list fixed; baseline and both release candidate builds green. |
| B-003 | High | Open | Persistent release signing and update compatibility not yet established. |
| B-004 | High | Open | Physical S Pen, print/cut calibration, and exported SVG/DXF tested by actual Cameo pending. |
| B-005 | Medium | Open | Workspaces share core tools; advanced UI and dedicated editing modes incomplete. |
| B-006 | Medium | Partially resolved | Project archives and active document save/open implemented; project gallery/revision browsing pending. |
| B-007 | Medium | Open | Trace uses finite alpha grid, optional internal holes supported, and approximates curves; true-shape nesting, advanced vector paths and tiled exports pending. |

| B-008 | High | Open | Custom LiteRT models need Android runtime, quality, alpha and memory tests; no bundled trained weights. |
| B-009 | Blocker | Resolved | Maven Central HTTP 429 prevented initial V2 CI. Google-hosted mirror retry passed. |
