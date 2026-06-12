# ForzaDrive Windows Companion Scaffold

This folder is the implementation starting point for `docs/vision_futuro/VISION-01-windows-companion-app.md`.

The Android app now records and exports CSV/GPX sessions, so the fastest Windows MVP path is:

1. Consume live UDP on `localhost:20440`.
2. Broadcast parsed telemetry to `ws://localhost:8765` for the OBS overlay in `tools/streaming-overlay`.
3. Reuse exported CSV files with `tools/analysis/telemetry_analysis.py`.
4. Build a WinUI 3 shell around the same parser when the desktop UI work begins.

The cloud multiplayer relay prototype lives in `tools/multiplayer-dashboard`.
