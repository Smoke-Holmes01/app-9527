# 9527

一个轻量专注的原生 Android AI 对话与媒体创作客户端，基于开源项目 **[RikkaHub](https://github.com/rikkahub/rikkahub)**（[AGPL-3.0](LICENSE)）进行二次定制与精简衍生。

> **开源声明 / Attribution**
>
> This project (**9527**) is a public modified fork derived from [rikkahub/rikkahub](https://github.com/rikkahub/rikkahub) under the terms of the **GNU Affero General Public License v3.0 (AGPL-3.0)**.
>
> 原项目版权归属 RikkaHub 原作者及贡献者所有；本仓库为独立定制精简版本，遵循相同的 [AGPL-3.0](LICENSE) 开源协议公开全部修改后的源代码，不代表原项目官方发布。

---

## 主要改动说明

相比上游原版 RikkaHub，本分支主要进行了以下定制、增强与精简（最后修改整理于 2026-12）：

1. **应用独立标识与品牌重定制**
   - 应用更名为 **9527**，更换全新应用图标。
   - 使用独立包名 `applicationId = "me.chat.v9527"`（可与原版共存安装），并移除版本检查与自动更新弹窗逻辑。
   - 清理界面内、导出图片/Mermaid 水印、保存文件名前缀、OpenRouter 请求头（`X-Title` 改为 `9527`）、默认 `User-Agent`、MCP OAuth 回调页及 Phone Use 无障碍提示中的 RikkaHub 字样与外链。

2. **清理旧版图像生成，新增媒体供应商动态联动「提供商」**
   - 彻底移除已弃用的旧版图像生成模块（`imggen`、`GenMediaEntity`、`Provider.generateImage`/`editImage`）。
   - 在 **设置 → 媒体** 中新增「从已有提供商关联」向导：可直接关联已在「提供商」中配置好的 API Key 提供商，自动推断媒体协议并同步密钥、自定义请求头与已选模型；原提供商/模型被删除或修改时支持动态同步、解绑固化及级联清理提醒。

3. **精简冗余模块与设置项**
   - **关于页与第三方接入**：设置「关于」组仅保留「关于」单入口并按当前能力重写；移除赞助弹窗、请求日志、快速入门、Firebase / Google Services 以及上游 `RikkaHubSearchService`。
   - **Web 服务器（`:web`）**：移除内嵌 Ktor Web 服务器、前端 `web-ui/` 与 mDNS 发现。
   - **语音模块（`:speech`）**：移除 TTS、ASR、语音通话模式、音频录制权限与相关音效/按钮（保留历史 TTS 工具消息的兼容摘要展示）。
   - **内置提供商精简**：默认内置提供商精简为 **Google、OpenAI、Claude、DeepSeek** 4 家，移除 19 家旧中转内置条目与推荐列表；老配置升级时自动清理未填写个人 Key 的旧中转条目，用户已配置过 Key 或模型的条目自动转为自定义保留。
   - **独立 AI 翻译页**：移除独立翻译页面及历史表，完整保留对话消息内的单条翻译功能及其模型/提示词/思考强度配置。
   - **远程备份与扩展精简**：移除 WebDAV / S3 自动备份与提醒卡片，保留**本地 ZIP 导入导出**、第三方记录导入以及媒体创作上传用的 S3 配置；移除快捷消息、提示词注入（ModeInjection）与角色设定集（Lorebook），保留 **Agent Skills** 与**工作区 / 终端**。

4. **数据结构与兼容迁移**
   - Room 数据库由上游演进升级至 `v37`（`Migration_35_36`、`Migration_36_37`），平滑清理已移除功能对应的数据表与列；DataStore 规范化逻辑在读盘时自动清理失效引用。

---

## 保留的核心功能

- **多模型对话**：支持 OpenAI、Google Gemini、Anthropic Claude、DeepSeek 及兼容自定义 API，支持推理强度、多分支切换与记忆整理
- **媒体创作**：支持文生图 / 图生图 / 视频生成，支持直接关联已有对话模型提供商
- **工具与扩展**：联网搜索（Bing、Tavily、Exa、Zhipu、SearXNG 等）、MCP 服务器（含 OAuth）、Agent Skills、Proot 本地工作区 / SSH 终端、Phone Use 无障碍操控
- **文档与备份**：本地解析 PDF / DOCX / PPTX / EPUB，支持本地 ZIP 完整备份与恢复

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
