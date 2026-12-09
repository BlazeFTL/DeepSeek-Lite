# DeepSeek Lite

Small Android app that opens [DeepSeek](https://chat.deepseek.com) in its own window. Unofficial, not affiliated with DeepSeek.

Package: `com.blazeftl.deepseek` · Android 5.0+ · GPLv3

## Features

- **Element Blocker.** Shield button at the right end of the top bar. Tap it, tap **Select element to block**, tap the part of the page to hide. Saved selectors persist. Remove one with its X, or **Clear all blocks**.
- **Matching bars.** Status and navigation bars take the page colour (`#FFFFFF` light, `#151517` dark).
- **Uploads.** Several files or photos at once. Camera opens for capture inputs.
- **Downloads.** `blob:` and `data:` downloads are saved to Downloads.
- **Lighter.** Static files from `fe-static.deepseek.com` are cached for up to 30 days (256 MB max). Volcengine analytics hosts are dropped.
- **Assistant.** Long-press home opens the app with the cursor in the prompt box, once chosen under Default apps > Digital assistant app.
- **Back.** Closes an open dialog or the mobile sidebar first, then goes back in history, then leaves.

## Build

GitHub Actions workflow `Build APK` (`.github/workflows/BuildFork.yml`) builds a signed APK. Add these repository secrets first:

`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`

Run the workflow manually with **Create a release** to publish `DeepSeek-Lite-vX.Y.Z.apk`.

## Layout

- `assets/element_blocker.js`: blocker UI. Anchors to the rightmost button inside `.the-header`.
- `assets/theme_sync.js`: reports page colour on theme change (`body[data-ds-dark-theme]`).
- `assets/download_capture.js`: takes over `blob:` / `data:` downloads in every frame.
- `AssetCache.java`: disk cache and analytics blocklist.

## Credits

Based on [GeminiAssist-FTL](https://github.com/BlazeFTL/GeminiAssist-FTL), itself based on [geminiAssist](https://github.com/AcideFluorhydrique/geminiAssist).
