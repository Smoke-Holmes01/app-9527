<div align="center">

<img src="website/assets/icon.png" width="96" height="96" alt="9527 图标" />

# 9527

轻量专注的原生 Android AI 对话与媒体创作客户端，基于 Jetpack Compose 与 Material 3 Expressive 构建。

[English](README.md) | **简体中文**

[![GitHub Release](https://img.shields.io/github/v/release/Smoke-Holmes01/app-9527?style=flat-square&color=a78bfa)](https://github.com/Smoke-Holmes01/app-9527/releases/latest)
[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue?style=flat-square)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white)](https://github.com/Smoke-Holmes01/app-9527/releases/latest)
[![Website](https://img.shields.io/badge/Website-awesomekk.top%2Fchat-67e8f9?style=flat-square)](https://awesomekk.top/chat/)

[下载 APK](https://github.com/Smoke-Holmes01/app-9527/releases/latest) · [官方主页](https://awesomekk.top/chat/) · [提交反馈 / Issue](https://github.com/Smoke-Holmes01/app-9527/issues)

</div>

> [!NOTE]
> **开源声明 / Attribution（AGPL-3.0）**
>
> 本项目（**9527**）是基于开源项目 [rikkahub/rikkahub](https://github.com/rikkahub/rikkahub) 在 **GNU Affero General Public License v3.0 (AGPL-3.0)** 协议下进行的公开修改与精简衍生分支。
> 原项目版权归属 RikkaHub 原作者及贡献者所有；本仓库同样遵循 [AGPL-3.0](LICENSE) 开源协议公开全部修改后的源代码，不代表原项目官方发布。

---

## 核心特性

- **多模型对话** — 自由切换 **OpenAI**、**Google Gemini**、**Anthropic Claude**、**DeepSeek** 及任意 OpenAI 兼容 API，支持推理强度调节、消息多分支切换与重新生成、助手配置隔离、记忆整理及单条消息翻译。
- **媒体创作与对话内生图** — 支持文生图、图生图与视频生成；可在 **设置 → 媒体** 一键关联已有对话模型提供商并自动同步密钥与模型；同时内置 `generate_media_image` 工具，支持在对话中直接生成图片或按参考图编号改图。
- **联网搜索与 Agent 工具** — 内置 Bing、Tavily、Exa、智谱、SearXNG 联网搜索，原生支持 **MCP** 服务器（含 OAuth 授权）、**Agent Skills**、沙箱化 **PRoot 本地工作区与 SSH 终端**，以及 **Phone Use** 无障碍操控。
- **本地优先与双开共存** — 本地解析 PDF / DOCX / PPTX / EPUB 文档，支持本地 ZIP 完整备份与恢复，配置与对话全程保留在设备本地；采用独立包名 `me.chat.v9527`，可与原版 RikkaHub 共存安装。

---

## 三步快速开始

1. **下载安装包**：前往 [GitHub Releases](https://github.com/Smoke-Holmes01/app-9527/releases/latest) 或 [官方主页](https://awesomekk.top/chat/) 下载 `9527-v1.0.0-arm64-v8a.apk`（主流手机推荐）或 `9527-v1.0.0-universal.apk`。
2. **安装运行**：支持 Android 8.0+，使用独立包名 `me.chat.v9527`，不会覆盖手机上已有的 RikkaHub。
3. **配置使用**：打开 **设置 → 提供商** 填写你的 API Key 即可开始对话；如需媒体创作或对话内生图/改图，可在 **设置 → 媒体** 关联已有提供商并在助手中启用图像生成工具。

---

<details>
<summary><strong>相比上游 RikkaHub 的主要改动</strong>（点击展开）</summary>

1. **应用独立标识与品牌重定制**
   - 应用更名为 **9527**，更换全新启动图标，使用独立包名 `applicationId = "me.chat.v9527"`（可与原版共存安装），并移除版本检查与自动更新弹窗逻辑。
   - 清理界面内、导出图片/Mermaid 水印、保存文件名前缀（`9527_*`）、OpenRouter `X-Title`、默认 `User-Agent`、MCP OAuth 回调页（`app9527.local`）及 Phone Use 提示中的 RikkaHub 字样与外链。
2. **对话内生图工具与媒体供应商动态联动**
   - 彻底移除已弃用的旧版 `imggen` 模块（`GenMediaEntity`、`Provider.generateImage` / `editImage`）。
   - 在 **设置 → 媒体** 中新增「从已有提供商关联」向导：可直接关联已在「提供商」中配置好的 API Key 提供商，自动推断媒体协议并同步密钥、请求头与模型；支持动态同步、解绑固化及级联清理提醒。
   - 新增对话内生图工具 `generate_media_image`（`ImageGenerationTool` 与 `ChatImageReferences`），支持在聊天中按序号引用已有图片执行生成与改图编辑。
3. **精简冗余模块与设置项**
   - 设置「关于」组仅保留「关于」单入口并按 9527 重写；移除赞助弹窗、请求日志、快速入门、Firebase / Google Services、`FUNDING.yml` 以及上游 `RikkaHubSearchService`。
   - 移除 `:web`（内嵌 Ktor Web 服务器、`web-ui/` 与 mDNS）、`:speech`（TTS / ASR / 语音通话 / 录音权限）、独立翻译页面与历史（完整保留对话消息内的单条翻译）、WebDAV / S3 自动备份（保留本地 ZIP 备份恢复与媒体 S3 上传）、快捷消息与提示词库（ModeInjection / Lorebook，保留 Agent Skills 与工作区/终端）。
   - 默认内置提供商精简为 **Google、OpenAI、Claude、DeepSeek** 4 家，老配置升级时自动清理未填写个人 Key 的旧中转条目，已配置过的条目自动转为自定义保留。
4. **数据结构与兼容迁移**
   - Room 数据库升级至 `v37`（`Migration_35_36`、`Migration_36_37`），并通过 DataStore 规范化自动清理失效引用。

</details>

---

## 本地构建说明

### 1. 构建 Debug 版本
```bash
./gradlew assembleGithubDebug
```

### 2. 构建 Release 正式签名版本
在项目根目录 `local.properties` 中配置你自己的签名证书（请勿将密钥库与 `local.properties` 提交至仓库）：
```properties
storeFile=/path/to/your-release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```
然后执行：
```bash
./gradlew assembleGithubRelease
```

### 3. 单元测试与代码格式检查
```bash
./gradlew spotlessCheck
./gradlew test
```

---

## 开源协议

本项目继续基于 [GNU Affero General Public License v3.0 (AGPL-3.0)](LICENSE) 开源发布。任何对本仓库的进一步修改与分发，均须继续遵守 AGPL-3.0 协议并公开完整对应源代码。
