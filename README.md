<div align="center">

<img src="website/assets/icon.png" width="96" height="96" alt="9527 icon" />

# 9527

A streamlined, local-first native Android AI chat & media creation client built with Jetpack Compose and Material 3 Expressive.

**English** | [简体中文](README_ZH.md)

[![GitHub Release](https://img.shields.io/github/v/release/Smoke-Holmes01/app-9527?style=flat-square&color=a78bfa)](https://github.com/Smoke-Holmes01/app-9527/releases/latest)
[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue?style=flat-square)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white)](https://github.com/Smoke-Holmes01/app-9527/releases/latest)
[![Website](https://img.shields.io/badge/Website-awesomekk.top%2Fchat-67e8f9?style=flat-square)](https://awesomekk.top/chat/)

[Download APK](https://github.com/Smoke-Holmes01/app-9527/releases/latest) · [Official Website](https://awesomekk.top/chat/) · [Report Bug / Feedback](https://github.com/Smoke-Holmes01/app-9527/issues)

</div>

> [!NOTE]
> **Open-Source Attribution (AGPL-3.0)**
>
> This project (**9527**) is a public modified fork derived from [rikkahub/rikkahub](https://github.com/rikkahub/rikkahub) under the terms of the **GNU Affero General Public License v3.0 (AGPL-3.0)**.
> Original copyright belongs to the RikkaHub authors and contributors. This repository publishes the full modified source code under AGPL-3.0 and does not represent an official upstream release.

---

## Key Features

- **Multi-LLM Chat** — Switch seamlessly across **OpenAI**, **Google Gemini**, **Anthropic Claude**, **DeepSeek**, and any OpenAI-compatible API, with reasoning effort controls, message branching & regeneration, isolated assistants, memory management, and per-message translation.
- **Media Creation & In-Chat Image Generation** — Generate text-to-image, image-to-image, and video outputs in the Media Creation workspace, link existing API-Key providers in one tap under **Settings → Media** (automatically syncing keys, headers, and models), or let the assistant create and edit images with reference selection directly inside chat via `generate_media_image`.
- **Web Search & Agent Tools** — Built-in web search (Bing, Tavily, Exa, Zhipu, SearXNG), native **MCP** servers with OAuth, **Agent Skills**, sandboxed **PRoot local workspace & SSH terminal**, and **Phone Use** accessibility automation.
- **Local-First & Side-by-Side Friendly** — Parses PDF, DOCX, PPTX, and EPUB files locally, supports full local ZIP backup & restore, stores keys and chat history on-device, and uses an independent package ID (`me.chat.v9527`) so it coexists alongside upstream RikkaHub.

---

## Quick Start

1. **Download** `9527-v1.0.0-arm64-v8a.apk` *(recommended for modern Android phones)* or `9527-v1.0.0-universal.apk` from [GitHub Releases](https://github.com/Smoke-Holmes01/app-9527/releases/latest) or the [Official Website](https://awesomekk.top/chat/).
2. **Install** the APK on Android 8.0+ (uses independent package ID `me.chat.v9527`, so it will not overwrite RikkaHub).
3. **Configure** your API Key under **Settings → Providers**; optionally link a provider under **Settings → Media** and enable the image generation local tool in an assistant to create or edit images right inside chat.

---

<details>
<summary><strong>Changes from Upstream RikkaHub</strong> (click to expand)</summary>

Compared with upstream `rikkahub/rikkahub`, this fork focuses on streamlining, brand independence, and tighter media/chat integration:

1. **Independent Identity & Branding**
   - Renamed the app to **9527**, replaced the launcher icon, changed `applicationId` to `me.chat.v9527` (coexists with upstream RikkaHub), and removed automatic update checks/prompts.
   - Replaced user-facing RikkaHub references in exported image/Mermaid watermarks, saved filenames (`9527_*`), OpenRouter `X-Title`, default `User-Agent`, MCP OAuth callback page (`app9527.local`), and Phone Use prompts.
2. **In-Chat Image Generation & Media Provider Linking**
   - Removed the deprecated legacy `imggen` module (`GenMediaEntity`, `Provider.generateImage` / `editImage`).
   - Added **Link from existing provider** in **Settings → Media** to sync API keys, custom headers, and models dynamically from LLM providers (with unlinking & cascade cleanup).
   - Added the local `generate_media_image` tool (`ImageGenerationTool` + `ChatImageReferences`) so assistants can generate new images or edit selected chat images by reference right in conversation.
3. **Streamlined Modules & Settings**
   - Simplified **Settings → About** to a single **About** entry rewritten for 9527; removed sponsor dialogs, request log pages, quick-start prompts, Firebase/Google Services, `FUNDING.yml`, and upstream `RikkaHubSearchService`.
   - Removed `:web` (embedded Ktor Web server / `web-ui/` / mDNS), `:speech` (TTS / ASR / voice mode / `RECORD_AUDIO`), standalone Translator page & history (kept in-chat per-message translation), WebDAV/S3 auto-backup (kept local ZIP backup/restore & media S3 uploads), quick messages, and ModeInjection/Lorebook prompt libraries (kept Agent Skills & Workspaces/Terminal).
   - Trimmed default built-in providers to **Google, OpenAI, Claude, and DeepSeek** (auto-pruning unconfigured legacy presets on upgrade while keeping user-configured providers as custom entries).
4. **Schema & Data Migrations**
   - Upgraded Room database to `v37` (`Migration_35_36`, `Migration_36_37`) and added DataStore normalization to clean up removed references cleanly.

</details>

---

## Build from Source

### Debug APK
```bash
./gradlew assembleGithubDebug
```

### Signed Release APK
Add your keystore configuration in the project root `local.properties` (never commit `local.properties` or `.jks` files):
```properties
storeFile=/path/to/your-release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```
Then build:
```bash
./gradlew assembleGithubRelease
```

### Formatting & Unit Tests
```bash
./gradlew spotlessCheck
./gradlew test
```

---

## License

This project continues to be licensed under the [GNU Affero General Public License v3.0 (AGPL-3.0)](LICENSE). Any further modifications or distributions of this repository must comply with AGPL-3.0 and provide full corresponding source code.
