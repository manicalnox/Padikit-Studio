# V2.9 · Design and print
Audited 90c7206 against V2.8 APK revision 2d3fbf7. Reused snapMove, LayerLab, TraceStudio, sharpening, nesting, StickerStyle, physical offsets and animated inspectors. New UI lives in DesignTools. Filters and effects render through StudioRenderer. No new SDK, account, permission or machine connection.

# V2.8 · Advanced Trace Studio

Audited develop feb6245. Reused TraceMask, MaskComponents, TraceStudio, CutOutline.separate, asset store and history. Added enclosed fill, independent layer placement and a responsive trace panel. Stored workspace IDs, schema and application ID unchanged. No online services or cutter connection.

# V2.3–2.7 · 25 approved selections

Audit baseline 9850362 on develop. Current behavior and verification are in README.md and TEST_REPORT.md.

| IDs | Reused from the baseline | Added or refined |
| --- | --- | --- |
| D01–04, D06–09 | Clipped pan/zoom, delete, stack, coordinates, guides, distribution, device fonts | Search, preview, six variants, resizing retains contours |
| A01–05 | Automatic alpha/tone masks, outer edges, live threshold, detach, component split | Count and bound regions before committing, reuse mask, isolate pieces from groups |
| B01–07 | Nodes, handles, corners, trace simplification, Boolean operations | Editor simplification, open/rejoin, explicit pen mode, open exports |
| C01–02, C04 | Signed JTS polygon buffers | Multiple distances, normalized offset source, physical resize |
| E01, F04 | Rectangular copy grid | Contour nesting, print targets, preview exclusions, export validation |

Device, S Pen and physical print checks remain open. No machine control.
