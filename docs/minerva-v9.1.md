# Minerva V9.1 — Living Companion

The original V9.1 interactive desktop preview is preserved as modular HTML and 35 WebP atlases (280 cells). The 31 full-body/seated clips are used in the world; four bust atlases are retained separately by manifest kind. Runtime geometry is baked into the cells; the original high-resolution PNG kit and its per-source crop metadata are not included.

## Run
From repository root:
```sh
python3 tools/build_minerva_v91_preview.py
```
Open the generated self-contained HTML in a browser. Or serve app/src/main/assets/minerva_v9 over a local HTTP server and open preview.html.

The preview includes five navigation spots, small visibility-graph routes around monitor footprints, seated hold and reverse standing transition, animated idle, quiet-time routine and manual clip selection. It is a simulated desktop, not an Android application compositor. The Android integration is separate from this browser preview.

Expected standalone SHA-256: 9329b3575a86ff64b4366bf15aa7035762af3a4e2ccce18105122a155d85f333.

## Android RC46

The Android compositor now uses the bundled manifest and WebP atlases, a Kotlin visibility graph and state machine. No import needed. The floor is still an estimated reference plane and occlusion remains painter-ordered. The native controller is a port, not the browser runtime, and requires physical validation. Manual edge-sit poses remain free poses until environment interaction anchors exist.
