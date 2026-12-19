# Test report — 0.0.2
- Foundation CI run 50495346990 failed at SDK installation (sdkmanager: command not found, exit 127); all compilation/test tasks skipped.
- Added Android SDK setup action before SDK installation.
- Unit test sources: four canvas, three stroke, five document/history and two JSON codec tests.
- Local Android build: unavailable (Gradle and SDK absent). New CI status pending.
- Phone, stylus, and Cameo physical tests: not performed.
- Editor uses one active workspace; undo/redo history is session-only, autosave includes the current document, and changing artboard dimensions preserves layer geometry in mm.
