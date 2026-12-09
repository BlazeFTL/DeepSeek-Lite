# DeepSeek Lite

Small Android app that opens [DeepSeek](https://chat.deepseek.com) in its own window. Unofficial, not affiliated with DeepSeek.

Package: `com.blazeftl.deepseek` · Android 5.0+ · GPLv3

## Features

- **Element Blocker.** Shield button at the right end of the top bar. Tap it, tap **Select element to block**, tap the part of the page to hide. Saved selectors persist. Remove one with its X, or **Clear all blocks**. Selectors use stable traits only: tags, `ds-*` classes, `role`, `name`, `aria-label`, structure. Hashed class names like `_1aa2651` are ignored.
- **Code Collapser.** Code blocks collapse to 10 lines. **Expand** opens a fullscreen viewer with line numbers, copy, download and Back to close. Thinking blocks are skipped.
- **Matching bars.** Status and navigation bars take the page colour (`#FFFFFF` light, `#151517` dark).
- **Uploads.** Several files or photos at once. Camera opens for capture inputs.
- **Attach menu.** A **+** button replaces the paperclip and uses DeepSeek's own button style, in light and dark. Tap it for **Upload File**, **Upload Folder**, **GitHub Repo**, **Fetch Web Page** and **Other** (ZIP / multiple files, GitLab, Codeberg, HuggingFace). **Attach as** sets File (one `.txt` / `.md` attachment) or Text (inserted in the prompt box). Folders and repos skip build output, lock files and binaries. Repo and web links must be public `https://` URLs.
- **Downloads.** `blob:` and `data:` downloads are saved to Downloads.
- **Lighter.** Static files from `fe-static.deepseek.com` are cached for up to 30 days (256 MB max). Volcengine analytics hosts are dropped.
- **Assistant.** Long-press home opens the app with the cursor in the prompt box, once chosen under Default apps > Digital assistant app.
- **Back.** Closes the code viewer, an open dialog or the mobile sidebar first, then goes back in history, then leaves.

## Build

No secrets needed. GitHub Actions workflow `Build APK` (`.github/workflows/BuildFork.yml`) builds the APK and signs it with the key in `app/ftl-signing.p12`. Every build, from Actions or local, has the same signature, so updates install over the last one.

The key is public in this repo. The signature proves "same key as before", not who built the APK.

Run the workflow manually with **Create a release** to publish `DeepSeek-Lite-vX.Y.Z.apk`.

## Layout

- `assets/element_blocker.js`: blocker UI. Anchors to the rightmost button inside `.the-header`.
- `assets/code_blocks.js`: Code Collapser.
- `assets/better_attach.js`: attach menu. Hides the paperclip (the icon button right before the hidden file input) and puts the **+** button in its place.
- `BqBridge.java`: serves `/__bq/fetch` (public https only, local network blocked) and `/__bq/file` (picked folder) to the page. Both need a random per-launch token.
- `assets/theme_sync.js`: reports page colour on theme change (`body[data-ds-dark-theme]`).
- `assets/download_capture.js`: takes over `blob:` / `data:` downloads in every frame.
- `AssetCache.java`: disk cache and analytics blocklist.
- `app/ftl-signing.p12`: fixed signing key.

## Credits

Based on [GeminiAssist-FTL](https://github.com/BlazeFTL/GeminiAssist-FTL), itself based on [geminiAssist](https://github.com/AcideFluorhydrique/geminiAssist). Attach menu ported from Better Qwen.
