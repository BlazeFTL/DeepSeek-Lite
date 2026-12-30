<div align="center">

<img src="https://capsule-render.vercel.app/api?type=waving&height=200&color=0:4D6BFE,100:7C3AED&text=DeepSeek%20Lite&fontColor=ffffff&fontSize=56&fontAlignY=38&desc=DeepSeek%20in%20its%20own%20window&descSize=18&descAlignY=58" alt="DeepSeek Lite" width="100%">

<img src="fastlane/metadata/android/en-US/images/icon.png" alt="App icon" width="112">

### A small, fast Android app for [chat.deepseek.com](https://chat.deepseek.com)

[![Download](https://img.shields.io/badge/Download-Latest%20APK-4D6BFE?style=for-the-badge&logo=android&logoColor=white)](https://github.com/BlazeFTL/DeepSeek-Lite/releases/latest)

[![Release](https://img.shields.io/github/v/release/BlazeFTL/DeepSeek-Lite?style=flat-square&color=4D6BFE&logo=github&logoColor=white)](https://github.com/BlazeFTL/DeepSeek-Lite/releases)
[![Downloads](https://img.shields.io/github/downloads/BlazeFTL/DeepSeek-Lite/total?style=flat-square&color=7C3AED&logo=download&logoColor=white)](https://github.com/BlazeFTL/DeepSeek-Lite/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/BlazeFTL/DeepSeek-Lite/BuildFork.yml?branch=main&style=flat-square&logo=githubactions&logoColor=white&label=build)](https://github.com/BlazeFTL/DeepSeek-Lite/actions/workflows/BuildFork.yml)
[![Android](https://img.shields.io/badge/Android-5.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#install)
[![License](https://img.shields.io/github/license/BlazeFTL/DeepSeek-Lite?style=flat-square&color=blue)](LICENSE)
[![Stars](https://img.shields.io/github/stars/BlazeFTL/DeepSeek-Lite?style=flat-square&color=f5c518&logo=github&logoColor=white)](https://github.com/BlazeFTL/DeepSeek-Lite/stargazers)
[![Last commit](https://img.shields.io/github/last-commit/BlazeFTL/DeepSeek-Lite?style=flat-square&color=64748b)](https://github.com/BlazeFTL/DeepSeek-Lite/commits/main)

<br>

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Home" width="190">
&nbsp;
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Attach menu" width="190">
&nbsp;
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Element Blocker" width="190">
&nbsp;
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Code Collapser" width="190">

</div>

<br>

> [!NOTE]
> Unofficial. Not affiliated with DeepSeek. Use of the service is subject to DeepSeek's own terms.

## Highlights

|  |  |
| --- | --- |
| **Element Blocker** | Hide any part of the page for good. Selectors persist. |
| **Attach menu** | Files, folders, GitHub repos, web pages and more. |
| **Code Collapser** | Long code blocks fold to 10 lines with a fullscreen viewer. |
| **Think Collapser** | Thinking blocks collapse once the model is done. |
| **Matching bars** | Status and navigation bars follow light and dark mode. |
| **Lightweight** | Static files cached on disk. Analytics hosts dropped. |
| **In-app updates** | Checks GitHub Releases, shows the changelog, installs; reopen with one tap. |

## Install

1. Download the latest APK from [Releases](https://github.com/BlazeFTL/DeepSeek-Lite/releases/latest).
2. Allow installs from your browser or file manager when Android asks.
3. Open **DeepSeek Lite** and sign in.

Every build uses the same signing key, so updates install over the previous version.

The app checks for updates on start. After installing, tap **Open** in the installer. Android 9 and older reopens automatically.

## Features

### Element Blocker

Shield button at the right end of the top bar.

1. Tap the shield.
2. Tap **Select element to block**.
3. Tap the part of the page to hide.

Remove one block with its **X**, or use **Clear all blocks**. Selectors use stable traits only: tags, `ds-*` classes, `role`, `name`, `aria-label` and structure. Hashed class names like `_1aa2651` are ignored.

### Attach menu

A **+** button replaces the paperclip and uses DeepSeek's own button style, in light and dark.

| Item | Action |
| --- | --- |
| **Camera** / **Upload Photos** | Take or pick images. Several at once. |
| **Upload File** | Pick one or more files. |
| **Upload Folder** | Send a whole folder. |
| **GitHub Repo** | Pull a public repo. |
| **Fetch Web Page** | Pull a public page. |
| **Other** | ZIP or multiple files, GitLab, Codeberg, HuggingFace. |

**Attach as** picks the format:

- **File**: one `.txt` / `.md` attachment.
- **Text**: inserted into the prompt box.

Folders and repos skip build output, lock files and binaries. Repo and web links must be public `https://` URLs.

### Code Collapser

Code blocks collapse to 10 lines. **Expand** opens a fullscreen viewer with line numbers, copy and download. Back closes it. Thinking blocks are skipped.

### Think Collapser

The thinking block stays open while the model thinks, then collapses. Old chats open collapsed. Tap the header to open or close it.

### More

- **Matching bars.** Status and navigation bars take the page colour (`#FFFFFF` light, `#151517` dark).
- **Uploads.** Several files or photos at once. Camera opens for capture inputs.
- **Downloads.** `blob:` and `data:` downloads are saved to Downloads.
- **Lighter.** Static files from `fe-static.deepseek.com` are cached for up to 30 days (256 MB max). Volcengine analytics hosts are dropped.
- **Assistant.** Long-press home opens the app with the cursor in the prompt box. Choose it under **Default apps > Digital assistant app**.
- **Back.** Closes the code viewer, an open dialog or the mobile sidebar first, then goes back in history, then leaves.

## Build

No secrets needed.

[![Build APK](https://img.shields.io/badge/Actions-Build%20APK-2088FF?style=flat-square&logo=githubactions&logoColor=white)](https://github.com/BlazeFTL/DeepSeek-Lite/actions/workflows/BuildFork.yml)

The `Build APK` workflow (`.github/workflows/BuildFork.yml`) builds the APK and signs it with the key in `app/ftl-signing.p12`. Every build, from Actions or local, has the same signature.

Run the workflow manually with these options:

| Option | Action |
| --- | --- |
| **Create a release** | Publish `DeepSeek-Lite-vX.Y.Z.apk` with a generated changelog. |
| **Bump version** | 1.0.0, 1.0.1 ... 1.0.9, 1.1.0. |
| **Shrink APK** | R8, resource shrinking, image optimization. On by default. |

Local build:

```sh
./gradlew assembleRelease
```

> [!WARNING]
> The signing key is public in this repo. The signature proves "same key as before", not who built the APK.

<details>
<summary><b>Project layout</b></summary>

<br>

| Path | Purpose |
| --- | --- |
| `assets/element_blocker.js` | Blocker UI. Anchors to the rightmost button inside `.the-header`. |
| `assets/code_blocks.js` | Code Collapser. |
| `assets/think_collapse.js` | Think Collapser. |
| `assets/better_attach.js` | Attach menu. Hides the paperclip and puts the **+** button in its place. |
| `assets/theme_sync.js` | Reports page colour on theme change (`body[data-ds-dark-theme]`). |
| `assets/download_capture.js` | Takes over `blob:` / `data:` downloads in every frame. |
| `BqBridge.java` | Serves `/__bq/fetch` (public https only, local network blocked) and `/__bq/file` (picked folder) to the page. Both need a random per-launch token. |
| `AssetCache.java` | Disk cache and analytics blocklist. |
| `Updater.java`, `UpdateReceiver.java` | In-app update, install and reopen. |
| `app/ftl-signing.p12` | Fixed signing key. |

</details>

<details>
<summary><b>Quick facts</b></summary>

<br>

| | |
| --- | --- |
| Package | `com.blazeftl.deepseek` |
| Min SDK | 21 (Android 5.0) |
| Target SDK | 35 |
| Language | Java |
| License | GPLv3 |

</details>

## Credits

Based on [GeminiAssist-FTL](https://github.com/BlazeFTL/GeminiAssist-FTL), itself based on [geminiAssist](https://github.com/AcideFluorhydrique/geminiAssist). Attach menu ported from Better Qwen.

## License

[GPLv3](LICENSE)

<div align="center">
<sub>Made by <a href="https://github.com/BlazeFTL">BlazeFTL</a></sub>
</div>
