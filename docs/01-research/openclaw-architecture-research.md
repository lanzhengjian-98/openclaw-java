# OpenClaw 架构深度调研报告

**调研日期：** 2026-03-22
**调研目的：** 为 OpenClaw Java 版本技术方案设计提供基础参考
**文档版本：** v1.0

---

## 目录

1. [项目概述](#1-项目概述)
2. [发展历史](#2-发展历史)
3. [整体架构](#3-整体架构)
4. [核心模块详解](#4-核心模块详解)
   - 4.1 [Gateway 控制平面](#41-gateway-控制平面)
   - 4.2 [WebSocket 协议详解](#42-websocket-协议详解)
   - 4.3 [Agent Runtime（Pi Agent）](#43-agent-runtimepi-agent)
   - 4.4 [Channel 适配层](#44-channel-适配层)
   - 4.5 [Skills 系统](#45-skills-系统)
   - 4.6 [Session 模型](#46-session-模型)
   - 4.7 [Memory 记忆系统](#47-memory-记忆系统)
   - 4.8 [Security 安全模型](#48-security-安全模型)
   - 4.9 [Canvas / A2UI](#49-canvas--a2ui)
   - 4.10 [自动化与调度](#410-自动化与调度)
   - 4.11 [多 Agent 路由](#411-多-agent-路由)
   - 4.12 [伴侣应用](#412-伴侣应用)
5. [技术栈](#5-技术栈)
6. [消息协议详解](#6-消息协议详解)
7. [Channel 集成详情](#7-channel-集成详情)
8. [部署与运维](#8-部署与运维)
9. [代码仓库结构](#9-代码仓库结构)
10. [官方组织仓库列表](#10-官方组织仓库列表)
11. [项目统计与社区](#11-项目统计与社区)
12. [参考资料来源](#12-参考资料来源)

---

## 1. 项目概述

### 1.1 是什么

OpenClaw 是一个**本地优先（local-first）的开源个人 AI 助手平台**，允许用户在自己的设备上（笔记本、家庭服务器或 VPS）运行一个自托管的 AI 代理（Agent），并通过用户已经在使用的聊天应用（WhatsApp、Telegram、Discord、Slack、iMessage 等 21+ 平台）进行交互。

官方自述：
> "Your own personal AI assistant. Any OS. Any Platform. The lobster way. 🦞"

### 1.2 核心价值主张

1. **本地优先** — 数据不经过第三方服务器，运行在用户自己控制的设备上
2. **多 Channel 接入** — 通过用户已有的 IM 平台作为主交互界面，无需专用客户端
3. **工具使用型 Agent** — 真正的自主代理，具备浏览器自动化、文件操作、定时任务、跨平台消息发送等能力
4. **可扩展的 Skills 生态** — 基于 Markdown 的技能系统，100+ 内置技能，公开的 ClawHub 注册表拥有 13,000+ 社区技能
5. **持久化记忆** — 跨会话的语义记忆系统，支持向量搜索
6. **心跳机制（Heartbeat）** — 代理可以主动监控并行动，而非仅响应用户指令

### 1.3 与 SaaS 助手的核心差异

| 特性 | OpenClaw | SaaS AI 助手 |
|------|----------|-------------|
| 数据存储位置 | 用户自己的机器 | 服务商服务器 |
| 主动触发 | 支持（心跳、定时任务） | 仅响应式 |
| 计算机访问 | 完整 Shell/浏览器 | 受限 |
| 持久记忆 | 本地 SQLite + Markdown | 云端 |
| 部署成本 | 自托管（免费） | 按月订阅 |

---

## 2. 发展历史

### 2.1 时间线

```
2025-04  Peter Steinberger (@steipete) 退休后重新开始写代码，探索 AI 辅助编程
2025-11  以 "Clawdbot" 名字首次发布（Claude + 龙虾爪 Claw 合成词）
         发布后 24 小时内获得 9,000 stars，72 小时内达到 60,000 stars
2026-01  Anthropic 发出商标要求，认为 "Clawdbot" 与 "Claude" 商标过于相似
2026-01-27  改名为 "Moltbot"（龙虾蜕壳 Molt 含义，寓意蜕变）
            改名操作失误，社交媒体账号在切换瞬间被抢注，诈骗者随即发行
            假代币 $CLAWD，市值最高达 1600 万美元后崩盘
2026-01-29  最终定名 "OpenClaw"（Open Source + 龙虾爪），完成基础设施迁移
            重新定位为模型无关的开源基础设施，不再绑定任何单一 AI 提供商
2026-02    GitHub stars 突破 200,000，成为 GitHub 历史上增长最快的开源项目之一
2026-02-15 Steinberger 宣布加入 OpenAI，项目移交给独立开源基金会，OpenAI 成为赞助商
2026-03    GitHub stars 达 328,000+，forks 63,700+，contributors 600+
```

### 2.2 项目创始人

**Peter Steinberger (@steipete)**，奥地利软件开发者，PSPDFKit 创始人（PDF SDK 公司，后被 Insight Partners 以约 1 亿美元收购）。退休后重返编程，利用 AI 辅助开发构建了 OpenClaw。

### 2.3 名称溯源

| 名称 | 时期 | 说明 |
|------|------|------|
| Clawdbot | 2025-11 ~ 2026-01-27 | Claude + Claw + Bot |
| Moltbot | 2026-01-27 ~ 2026-01-29 | 龙虾蜕壳（Molt） |
| Molty | 过渡期内部称谓 | 非正式 |
| OpenClaw | 2026-01-29 至今 | 正式名称 |

同期相关项目：Moltbook（病毒式传播的项目，带动了 OpenClaw 声量）；Clawd/Molty（内部 AI 虚拟助手，OpenClaw 前身）。

### 2.4 战略演进（2026年2月后）

- **Kimi Claw**（月之暗面 Moonshot AI）：浏览器原生实现，预加载 5,000+ 技能
- **百度集成**：嵌入其 7 亿用户规模的搜索应用
- **MaxClaw**（MiniMax）：$19/月托管部署，含预训练专家配置
- 社区出现 **"大脑与肌肉"** 模式：用 Claude Opus 4.6 做决策大脑，搭配 Codex/Grok 等专业模型做执行

---

## 3. 整体架构

### 3.1 架构总览

OpenClaw 采用 **Hub-and-Spoke（轮毂辐条）架构**，以 Gateway 为中心控制平面：

```
┌─────────────────────────────────────────────────────────────────┐
│                        用户界面层                                 │
│  CLI  │  Web Control UI  │  macOS App  │  iOS Node  │  Android Node│
└────────────────────────────┬────────────────────────────────────┘
                             │ WebSocket ws://127.0.0.1:18789
                             │
┌────────────────────────────▼────────────────────────────────────┐
│                    Gateway 控制平面                               │
│                                                                   │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────────────┐   │
│  │  WS RPC 服务器│  │ 会话管理器   │  │   Channel 路由器      │   │
│  │ (port 18789) │  │ (SessionMgr) │  │  (ChannelOrchestrator)│   │
│  └──────────────┘  └──────────────┘  └──────────────────────┘   │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────────────┐   │
│  │  认证/鉴权层  │  │  工具策略引擎 │  │   配置系统(Zod/JSON5) │   │
│  │  (Auth/RBAC) │  │ (ToolPolicy) │  │  (~/.openclaw/...) │   │
│  └──────────────┘  └──────────────┘  └──────────────────────┘   │
└────────────────────────────┬────────────────────────────────────┘
                             │
              ┌──────────────┼──────────────┐
              │              │              │
┌─────────────▼──┐  ┌────────▼───────┐  ┌──▼──────────────────┐
│  Agent Runtime  │  │ Channel 适配层  │  │  Memory & Storage   │
│  (Pi Agent)     │  │                │  │                     │
│  - 上下文组装   │  │  WhatsApp      │  │  JSONL Sessions     │
│  - LLM 调用     │  │  Telegram      │  │  MEMORY.md          │
│  - Tool 执行    │  │  Discord       │  │  SQLite 向量索引     │
│  - 流式响应     │  │  Slack...21+   │  │  credentials/       │
└────────────────┘  └────────────────┘  └─────────────────────┘
              │
    ┌─────────▼──────────┐
    │   LLM Providers     │
    │  Anthropic/OpenAI   │
    │  Google/Local...    │
    └────────────────────┘
```

### 3.2 数据流向（端到端消息流）

```
阶段 1 - 接入（<10ms）
  IM 平台（WhatsApp 等）发来消息
    → Channel 插件（如 Baileys for WhatsApp）接收 WebSocket 事件
    → 适配器提取文本、附件、元数据，标准化为统一事件格式

阶段 2 - 访问控制与路由（<10ms）
    → dmPolicy 检查（pairing/allowlist/open/disabled）
    → 解析目标 Session Key（基于 dmScope 配置）
    → 多代理绑定解析，确定目标 Agent

阶段 3 - 上下文组装（<100ms）
    → 从磁盘加载 Session 历史（JSONL 追加日志）
    → 查询 Memory 语义搜索（混合 BM25 + 向量）
    → 构建系统提示（AGENTS.md + SOUL.md + Skills 片段）

阶段 4 - 模型调用（200-500ms 首 token）
    → 向配置的 LLM Provider（Anthropic/OpenAI 等）发送请求
    → 流式接收 assistant deltas

阶段 5 - Tool 执行（bash ~100ms，browser 1-3s）
    → 拦截 tool_call 请求
    → 应用工具策略（允许/拒绝/沙箱）
    → 执行工具（可在 Docker 容器内）
    → 将结果流式返回模型

阶段 6 - 响应投递
    → 分块（Chunking）处理，适配平台消息长度限制
    → 通过 Channel API 发送
    → 持久化对话状态到 JSONL 文件
```

---

## 4. 核心模块详解

### 4.1 Gateway 控制平面

#### 核心职责

Gateway 是整个系统的"神经中枢"，是一个长运行的 Node.js 单进程，承载以下职责：

- **WebSocket RPC 服务器**：监听 `ws://127.0.0.1:18789`，处理所有客户端通信
- **会话生命周期管理**：每个 Channel + 发送者 + Agent 组合有独立的会话状态
- **Channel 编排**：同时维护 20+ 平台的长连接
- **认证与鉴权**：基于 RBAC 的角色权限控制
- **配置热加载**：使用 JSON5 + Zod 验证的配置系统，支持热重载
- **工具策略引擎**：多层次的工具允许/拒绝策略
- **Canvas 服务**：HTTP 服务器服务 Canvas（`/__openclaw__/canvas/`）和 A2UI（`/__openclaw__/a2ui/`）

#### 关键源文件（来自代码库结构）

| 文件路径 | 职责 |
|---------|------|
| `src/gateway/server.impl.ts` | 生命周期管理与插件初始化 |
| `src/gateway/protocol/schema.ts` | TypeBox 协议 Schema 定义（PROTOCOL_VERSION=3） |
| `src/gateway/protocol/schema/protocol-schemas.ts` | ~180+ RPC 方法 Schema 注册表 |
| `src/agents/piembeddedrunner.ts` | Pi Agent 嵌入式执行器 |
| `src/plugins/loader.ts` | 插件动态加载器 |

#### 单 Gateway 约束

每台主机只能运行一个 Gateway，这是由以下原因决定的：
- WhatsApp（Baileys）协议强制单设备限制
- 所有 Channel 状态集中在单进程管理

#### 对外暴露端口（默认）

| 端口 | 用途 |
|------|------|
| 18789 | Gateway 主端口（WebSocket + HTTP） |
| 18793 | Canvas 独立服务端口（可选分离部署） |

---

### 4.2 WebSocket 协议详解

#### 协议版本

**当前协议版本：3**（`PROTOCOL_VERSION = 3`，定义于 `src/gateway/protocol/schema.ts`）

#### 传输格式

- 传输层：WebSocket
- 帧格式：JSON 文本帧
- 所有帧通过 **Ajv** 基于 JSON Schema 进行校验（Schema 由 **TypeBox** 生成）
- Schema 生成命令：`pnpm protocol:gen`、`pnpm protocol:gen:swift`、`pnpm protocol:check`

#### 帧类型

**1. 请求帧（Request Frame）**
```json
{
  "type": "req",
  "id": "<uuid-idempotency-key>",
  "method": "<rpc-method-name>",
  "params": { ... }
}
```
- 所有有副作用的操作（`send`、`agent` 等）**必须**提供幂等性 key（`id`）
- Server 维护短期去重缓存，保证安全重试

**2. 响应帧（Response Frame）**
```json
{
  "type": "res",
  "id": "<matching-request-id>",
  "ok": true,
  "payload": { ... }
}
```
或错误响应：
```json
{
  "type": "res",
  "id": "<matching-request-id>",
  "ok": false,
  "error": {
    "code": "ERROR_CODE",
    "message": "human readable message",
    "details": { ... }
  }
}
```

**3. 事件帧（Event Frame）**
```json
{
  "type": "event",
  "event": "<event-name>",
  "payload": { ... },
  "seq": 123,
  "stateVersion": "..."
}
```
- 事件由 Server 主动推送，无需请求关联 ID
- **事件不重放**：客户端断线重连后必须主动刷新状态
- `seq` 用于序列追踪，客户端可检测事件丢失

#### 连接握手流程

```
Server → Client: connect.challenge 事件
{
  "type": "event",
  "event": "connect.challenge",
  "payload": { "nonce": "...", "ts": 1737264000000 }
}

Client → Server: connect 请求（第一帧必须是 connect）
{
  "type": "req",
  "id": "...",
  "method": "connect",
  "params": {
    "minProtocol": 3,
    "maxProtocol": 3,
    "client": {
      "id": "cli",
      "version": "1.2.3",
      "platform": "macos",
      "mode": "operator"
    },
    "role": "operator",
    "scopes": ["operator.read", "operator.write"],
    "auth": { "token": "..." },
    "device": {
      "id": "device_fingerprint",
      "publicKey": "...",
      "signature": "...",
      "signedAt": 1737264000000,
      "nonce": "..."
    }
  }
}

Server → Client: hello-ok 响应
{
  "type": "res",
  "id": "...",
  "ok": true,
  "payload": {
    "type": "hello-ok",
    "protocol": 3,
    "policy": { "tickIntervalMs": 15000 },
    "auth": {
      "deviceToken": "...",
      "role": "operator",
      "scopes": ["operator.read", "operator.write"]
    }
  }
}
```

- 非 JSON 或非 connect 开头帧会导致连接立即关闭
- 版本协商：server 拒绝不兼容的 `minProtocol`/`maxProtocol`

#### 角色与权限范围

**Operator 角色**（CLI、Web UI、macOS App 等控制面客户端）：
- `operator.read` — 读取状态
- `operator.write` — 发送消息、触发操作
- `operator.admin` — 管理配置
- `operator.approvals` — 审批 exec 请求
- `operator.pairing` — 管理设备配对

**Node 角色**（移动端、无头设备）：
- 声明 `role: "node"`，携带能力（caps）和命令许可（commands）
- `caps`：能力类别（camera、canvas、screen、location、voice）
- `commands`：允许执行的命令列表
- `permissions`：细粒度开关（如 `screen.record`、`camera.capture`）

#### 设备身份与配对

- **设备标识**：基于密钥对指纹派生的稳定 Device ID
- **本地连接**（loopback/同 tailnet 地址）：自动批准
- **远程连接**：需要签名 challenge-response，手动审批
- **设备令牌轮换**：`device.token.rotate`（需 `operator.pairing` 权限）
- **设备令牌吊销**：`device.token.revoke`

#### 主要 RPC 方法分组（~180+ 方法，11 个子模块）

来自 `src/gateway/protocol/schema/protocol-schemas.ts` 的模块划分：

| 模块 | 主要方法 | 说明 |
|------|---------|------|
| `agent.js` | agent 生命周期、事件、轮询、唤醒 | Agent 操作 |
| `agents-models-skills.js` | Agent 管理、模型选择、技能操作、工具目录 | 多 Agent 管理 |
| `channels.js` | Channel 配置、登录流程、语音合成 | Channel 管理 |
| `config.js` | 配置获取、打补丁、Schema 查询 | 配置管理 |
| `cron.js` | 定时任务增删查改、执行日志 | 调度 |
| `devices.js` | 设备配对流程、令牌管理 | 设备管理 |
| `exec-approvals.js` | 执行审批规则、快照 | 安全执行 |
| `frames.js` | 协议帧结构（请求/响应/事件/关闭） | 基础协议 |
| `logs-chat.js` | 聊天历史、消息发送、日志流、消息注入 | 消息管理 |
| `nodes.js` | 节点发现、调用、配对、事件处理 | Node 管理 |
| `sessions.js` | 会话管理 | 会话操作 |

#### 服务端推送事件类型

| 事件名 | 说明 |
|--------|------|
| `agent` | Agent 执行状态更新（turn 开始/结束、工具调用等） |
| `chat` | 新消息到达 |
| `presence` | 用户在线状态变化、输入指示器 |
| `health` | 健康状态快照（握手时初始推送） |
| `heartbeat` / `tick` | 定时心跳 |
| `cron` | 定时任务触发通知 |
| `connect.challenge` | 连接时的挑战 nonce |
| `exec.approval.requested` | exec 审批请求 |

---

### 4.3 Agent Runtime（Pi Agent）

#### 集成方式

OpenClaw 通过嵌入式方式使用 Pi Agent（来自 `@mariozechner/pi-coding-agent` 包），**直接 import**而不是作为子进程启动：

```typescript
import { createAgentSession } from '@mariozechner/pi-coding-agent';
// 核心入口：runEmbeddedPiAgent()
// 位于 src/agents/piembeddedrunner.ts
```

#### Pi 包层次结构

| 包名 | 职责 |
|------|------|
| `pi-ai` | 多 Provider LLM 通信层（Anthropic/OpenAI/Google 等） |
| `pi-agent-core` | Agent 循环 + 工具调用 |
| `pi-coding-agent` | 完整编码代理，内置工具集 |

#### Agent 会话创建流程

1. 实例化 `ResourceLoader`（携带 workspace 配置）
2. 调用 `createAgentSession()`，传入模型注册表、认证存储、工具定义
3. 通过 `applySystemPromptOverrideToSession()` 应用系统提示覆盖
4. 通过 `subscribeEmbeddedPiSession()` 订阅会话事件
5. 调用 `session.prompt(effectivePrompt, { images })` 触发对话轮次

#### 工具流水线

```
Pi 基础工具（codingTools: read/bash/edit/write）
    ↓
OpenClaw 定制（替换 bash 为 exec/process，沙箱化文件操作）
    ↓
扩展工具注入（Channel 特定工具、浏览器、Canvas、Cron 等）
    ↓
策略过滤（按 Profile/Provider/Agent/Group/Sandbox 多层过滤）
    ↓
Schema 规范化（适配 Gemini/OpenAI 的 quirks）
    ↓
Abort Signal 包装（支持取消）
```

工具策略优先级（后者覆盖前者）：
`Tool Profile → Provider Profile → Global → Provider → Agent → Group → Sandbox`

#### 事件订阅与流式响应

`subscribeEmbeddedPiSession()` 管理以下事件：

| 事件 | 说明 |
|------|------|
| `message_start` / `message_update` / `message_end` | 流式文本/思维链 |
| `tool_execution_start` / `tool_execution_update` / `tool_execution_end` | 工具执行状态 |
| `turn_start` / `turn_end` | 对话轮次边界 |
| `agent_start` / `agent_end` | Agent 生命周期 |
| `auto_compaction_start` / `auto_compaction_end` | 自动压缩 |

回调接口：`onBlockReply()`、`onPartialReply()`、`onToolResult()`、`onReasoningStream()`

#### Block Reply 流式分块

`EmbeddedBlockChunker` 管理文本流式响应的分块：
- 剥离 XML 风格的思维标签（`<think>`、`<thinking>`）
- 可选强制提取 `<final>` 标签内容
- 解析 reply 指令：`[[media:url]]`、`[[voice]]`、`[[reply:id]]`

流式模式配置（`agents.defaults.models[key].streaming`）：
- `partial`：实时流式（Telegram 下工具密集时体验较差，待确认是否有 bug）
- `block`：完整块投递（工具密集的多 Agent 场景推荐）

#### 模型与 Provider 配置

**支持的 LLM Provider：**
- Anthropic（Claude 系列，主力推荐）
- OpenAI（GPT 系列，含 Codex）
- Google（Gemini 系列）
- Minimax
- Moonshot（Kimi）
- 本地模型（GGUF via Ollama 等）
- 以及更多通过插件扩展

**模型故障转移机制：**
- 分类：`auth`、`rate_limit`、`quota`、`timeout`
- 触发 `FailoverError` 时自动轮换 auth profiles
- 每个 profile 有冷却时间追踪

**思维链级别（Thinking Level）：**
`minimal → low → medium → high → xhigh`（不支持时自动降级）

#### 系统提示构建（`buildAgentSystemPrompt()`）

系统提示由以下部分按顺序组合（Bootstrap 文件最多 20,000 字符截断）：

1. Pi Agent Core 基础指令（工具调用语法、安全护栏）
2. `AGENTS.md` — 操作规则、工作区配置
3. `SOUL.md` — 性格与语调（可选）
4. `TOOLS.md` — 用户自定义工具约定（可选）
5. 相关 Skills 片段（动态选择，按需注入）
6. Memory 语义搜索结果
7. 运行时元数据（时间戳、沙箱约束等）
8. 消息格式指令（`[[voice]]`、`[[media]]`、`[[silence]]` 标签）

---

### 4.4 Channel 适配层

#### 支持的平台（21+）

| 平台 | 接入库/方式 | 备注 |
|------|------------|------|
| WhatsApp | Baileys（WA 协议） | 主力平台 |
| Telegram | grammY（Bot API） | 主力平台 |
| Discord | discord.js | 主力平台 |
| Slack | Bolt SDK | 企业常用 |
| Google Chat | 官方 API | |
| Signal | signal-cli | |
| iMessage（BlueBubbles） | BlueBubbles 桥接 | |
| iMessage（原生） | macOS 私有 API | 仅 macOS |
| Microsoft Teams | Teams Bot | 企业 |
| Matrix | matrix-js-sdk | |
| IRC | 标准 IRC | |
| Feishu/飞书 | 飞书 Bot API | |
| LINE | Line Messaging API | |
| Mattermost | Mattermost API | |
| Nextcloud Talk | Nextcloud API | |
| Nostr | Nostr 协议 | |
| Synology Chat | Synology API | |
| Tlon | Tlon API | |
| Twitch | Twitch Chat | |
| Zalo / Zalo Personal | Zalo API | |
| WebChat | 内置 Web UI | |

#### Channel 插件架构

每个 Channel 作为插件位于 `extensions/<platform>/`，实现 `Channel` 接口（来自 `src/plugin-sdk/`），通过 `OpenClawPluginApi` 注册：

```
Channel 插件职责：
  1. 认证处理（QR 码、Bot Token、OAuth 等）
  2. 入站消息标准化（文本提取、媒体附件、线程/回复上下文）
  3. 访问控制（allowlist、DM pairing、群组 mention 要求）
  4. 出站格式化（Markdown 方言转换、消息分块、平台限制适配）
  5. 生命周期钩子（连接/断线/配置变更响应）
```

#### 消息分块（Chunking）

不同平台有不同的消息长度限制，分块策略可配置：

```json5
{
  "channels": {
    "telegram": {
      "chunking": {
        "mode": "length",  // "length"（字符数）或 "newline"（段落边界）
        "maxLength": 4096
      }
    }
  }
}
```

#### 媒体管道

- 图片、音频、视频的上传与接收
- 转码处理
- 临时文件生命周期管理
- 大小限制（Size Cap）
- 音频转文字（Transcription Hooks）

---

### 4.5 Skills 系统

#### 三层架构与优先级

```
优先级（高→低）：
  Workspace Skills（<workspace>/skills）      ← 最高优先级
      ↓
  Managed/Local Skills（~/.openclaw/skills）  ← 中等优先级（所有 Agent 共享）
      ↓
  Bundled Skills（npm 包内置）                ← 最低优先级
```

额外技能目录：通过 `skills.load.extraDirs` 配置额外路径。

#### SKILL.md 格式规范

每个 Skill 是一个目录，包含 `SKILL.md` 文件（YAML frontmatter + Markdown 说明）：

```markdown
---
name: image-lab
description: Generate or edit images via a provider-backed image workflow
metadata: {"openclaw":{"requires":{"bins":["uv"],"env":["GEMINI_API_KEY"]},"primaryEnv":"GEMINI_API_KEY","emoji":"🎨","os":["darwin","linux"]}}
homepage: https://example.com/image-lab
user-invocable: true
disable-model-invocation: false
command-dispatch: tool
command-tool: image_generate
command-arg-mode: raw
---

<Skill 的说明文档，LLM 可读...>
```

**frontmatter 关键字段：**

| 字段 | 说明 |
|------|------|
| `name` | 技能唯一标识 |
| `description` | 简短描述（会注入系统提示） |
| `metadata` | 单行 JSON，包含 `openclaw` 配置 |
| `homepage` | macOS Skills UI 展示 URL |
| `user-invocable` | 是否暴露为斜杠命令（默认 true） |
| `disable-model-invocation` | 是否从模型提示中排除（默认 false） |
| `command-dispatch` | 设为 `tool` 时绕过模型直接路由到工具 |

#### 加载时门控（Gating）

技能在加载时通过 `metadata.openclaw.requires` 过滤：

```json
{
  "openclaw": {
    "requires": {
      "bins": ["uv"],          // PATH 上必须存在的二进制文件
      "anyBins": ["ffmpeg"],   // 至少存在其中一个
      "env": ["GEMINI_API_KEY"], // 必须配置的环境变量或配置项
      "config": ["browser.enabled"] // openclaw.json 中必须为 truthy 的路径
    },
    "always": true,     // 绕过所有门控（可选）
    "os": ["darwin"]    // 平台限制
  }
}
```

#### 懒加载模式

Skills **不全量注入**系统提示，而是以元数据（名称、描述、文件路径）的形式列出，模型按需 `read` SKILL.md 文件。这避免了上下文窗口膨胀。

#### Token 开销估算

- 基础开销（存在 ≥1 个技能时）：195 字符
- 每个技能：97 字符 + XML 转义后的 `<name>`、`<description>`、`<location>` 长度
- 约 97 字符 ≈ 24 tokens（按 OpenAI tokenizer ~4 字符/token）

#### Skills 热重载

```json5
{
  "skills": {
    "load": {
      "watch": true,
      "watchDebounceMs": 250
    }
  }
}
```

技能快照在会话开始时生成，同一会话内的后续轮次复用该快照；SKILL.md 修改在下次新会话时生效。

#### ClawHub 技能注册表

- 地址：https://clawhub.com
- 技能数量：13,729+（截至 2026-02-28）
- 搜索方式：向量嵌入语义搜索，不是纯关键词
- 版本管理：semver，含 changelog，支持 `latest` 标签，每个版本提供 zip 下载
- CLI 操作：`clawhub install <slug>`、`clawhub update --all`、`clawhub sync --all`

**GitHub 存档仓库**：`openclaw/skills` — clawhub.com 所有历史版本归档

#### openclaw.json 配置示例

```json5
{
  "skills": {
    "entries": {
      "image-lab": {
        "enabled": true,
        "apiKey": { "source": "env", "provider": "default", "id": "GEMINI_API_KEY" },
        "env": { "GEMINI_API_KEY": "KEY_HERE" },
        "config": { "endpoint": "https://example.com", "model": "nano-pro" }
      }
    },
    "allowBundled": ["image-lab", "web-search"], // 仅允许列出的内置技能
    "load": {
      "extraDirs": ["/path/to/shared-skills"]
    }
  }
}
```

---

### 4.6 Session 模型

#### Session Key 结构

Session 通过组合 Channel + Peer 等信息解析为结构化 Key：

| 场景 | Session Key 格式 |
|------|----------------|
| 主会话（操作者） | `agent:<agentId>:main` |
| 私信会话 | `agent:<agentId>:<channel>:dm:<peerId>` |
| 群组会话 | `agent:<agentId>:<channel>:group:<groupId>` |
| 群组频道 | `agent:<agentId>:<channel>:channel:<channelId>` |
| Telegram 论坛话题 | `agent:<agentId>:telegram:group:<id>:topic:<threadId>` |
| 定时任务 | `cron:<jobId>` |

#### dmScope 模式（控制 DM 会话隔离）

| 模式 | 说明 | 推荐场景 |
|------|------|----------|
| `main` | 所有 DM 共享同一个主会话 | 单用户跨设备 |
| `per-peer` | 按发送者跨 Channel 隔离 | 多用户共享代理 |
| `per-channel-peer` | 按 Channel + 发送者隔离 | 安全推荐配置 |
| `per-account-channel-peer` | 多账号 Channel 进一步隔离 | 多账号场景 |

#### 持久化格式

会话以 **JSONL** 格式追加写入磁盘：
- 路径：`~/.openclaw/agents/<agentId>/sessions/<sessionId>.jsonl`
- 每行一个事件：消息内容、工具调用/结果、token 统计、投递状态等
- 支持会话分叉（fork），子会话继承父上下文但不反向修改父状态

#### 会话生命周期

```
创建 → 激活 → (对话轮次循环) → 自动压缩（Context Compaction）→ 剪枝（Pruning）→ 过期清理
                                   ↑
                              Memory Flush（持久化记忆前置步骤）
```

**自动压缩（Auto-Compaction）触发条件：**
- 当 tokens 超过 `contextWindow - reserveTokensFloor - softThresholdTokens` 时
- 触发前先执行 Memory Flush（静默代理轮次，将关键信息写入 MEMORY.md）
- 每个压缩周期只触发一次 flush（防止重复）

#### 队列模式（Queue Mode）

| 模式 | 行为 |
|------|------|
| `collect` | 合并积压消息，作为一次输入处理 |
| `steer` | 注入当前运行中的会话 |
| `followup` | 等待当前轮次完成后处理 |
| `steer-backlog` | 同时支持 steer 和 backlog 处理 |

#### 命令并发 Lane

| Lane | 默认并发数 |
|------|----------|
| `main` | 4 |
| sub-agents | 8 |
| cron | 并行（无限制） |

#### 会话上下文管理

- **History Limit**：DM 和 Group 分别配置，`historyLimit: 0` 禁用上下文
- **Compaction 模式**：
  - Safeguard 模式：自适应 token 预算 + 工具失败/文件操作摘要
  - Cache-TTL 模式：根据访问时间戳剔除过期缓存内容
- **Pruning**：仅在内存中裁减工具结果，不修改磁盘 JSONL

#### 会话内可切换参数

用户可在对话中用斜杠命令切换（Telegram/WhatsApp/Slack/Discord/Teams/WebChat 等支持）：

| 命令 | 作用 |
|------|------|
| `/status` | 显示当前模型、tokens、费用 |
| `/new` 或 `/reset` | 重置会话 |
| `/compact` | 手动触发上下文压缩 |
| `/think <level>` | 调整思维链级别 |
| `/verbose on\|off` | 输出详细程度 |
| `/usage off\|tokens\|full` | 使用量页脚显示 |
| `/restart` | 重启 Gateway |
| `/activation mention\|always` | 群组激活模式切换 |

---

### 4.7 Memory 记忆系统

#### 四层记忆架构

```
Layer 4: 语义向量搜索 (SQLite + sqlite-vec)
    ↑
Layer 3: MEMORY.md — 长期精选记忆（仅主会话加载）
    ↑
Layer 2: memory/YYYY-MM-DD.md — 每日追加日志
    ↑
Layer 1: JSONL Session 上下文（活跃会话）
```

- 每日日志：session 启动时加载今日和昨日日志
- 长期记忆：仅私密会话（DM）中加载 MEMORY.md；`memory.md` 作为备用

#### 向量搜索实现

| 配置项 | 详情 |
|--------|------|
| 存储路径 | `~/.openclaw/memory/<agentId>.sqlite`（可通过 `agents.defaults.memorySearch.store.path` 配置，支持 `{agentId}` 占位符） |
| 向量相似度 | Cosine 相似度，SQLite + sqlite-vec 扩展加速 |
| 全文搜索 | SQLite FTS5 虚拟表（BM25 算法） |
| 混合搜索权重 | 向量 70% + BM25 30%（默认） |
| 后处理 | MMR 多样性重排 + 时间衰减 |
| 分块参数 | ~400 tokens，80 token 重叠 |

#### Embedding Provider 优先级

```
本地 GGUF 模型（如有配置）
    → OpenAI text-embedding-3-small
    → Google Gemini 嵌入
    → Voyage / Mistral / Ollama
    → （降级）仅 BM25 关键词搜索
```

#### 索引更新机制

- 文件监听器监控 `MEMORY.md`、`memory/` 目录及 `memorySearch.extraPaths`
- 修改后防抖 1.5 秒触发脏标记
- 同步时机：session 启动时、执行搜索时、或定时间隔
- 实验性功能：`experimental.sessionMemory: true` 可对 Session JSONL 也建立索引

#### Memory Flush（压缩前记忆持久化）

在自动压缩触发前，系统启动一次静默代理轮次：
- 默认系统提示："Session nearing compaction. Store durable memories now."
- 跳过条件：workspace 访问为只读或禁用时
- 每个压缩周期仅触发一次

---

### 4.8 Security 安全模型

#### 七层防御体系

```
Layer 1: Gateway Token 认证（网络层）
Layer 2: 设备配对与信任（设备层）
Layer 3: Channel Allowlist（消息来源层）
Layer 4: 工具策略 Allow/Deny（能力层）
Layer 5: Exec 审批（执行层）
Layer 6: Docker 沙箱隔离（执行环境层）
Layer 7: Send Policy（出站管控层）
```

#### DM 访问策略（dmPolicy）

| 策略 | 行为 | 推荐场景 |
|------|------|----------|
| `pairing`（默认） | 未知发送者收到 6 位配对码（1小时有效），消息被拦截直至批准；最多 3 个待处理请求 | 个人使用默认 |
| `allowlist` | 未知发送者直接拒绝，无配对仪式 | 严格访问控制 |
| `open` | 公开访问，需在 allowFrom 中明确添加 `"*"` | 危险，慎用 |
| `disabled` | 忽略所有 DM | 完全关闭 |

配对管理：
```bash
openclaw pairing list <channel>
openclaw pairing approve <channel> <code>
```

#### 群组访问控制

- 默认策略：`groupPolicy: "allowlist"`（仅明确配置的群组响应）
- Mention 门控：默认 `requireMention: true`（必须 @bot 才响应）
- 隐式 Mention：回复 bot 消息计为 Mention（支持 Telegram/WhatsApp/Slack/Discord/Teams）
- 群组历史：`pending-only` 模式（仅保留会触发回复的消息上下文）

#### 危险工具默认拒绝

以下工具建议对非可信发送者拒绝：

```json5
{
  "tools": {
    "deny": ["gateway", "cron", "sessions_spawn", "sessions_send"]
  }
}
```

#### Docker 沙箱

```json5
{
  "sandbox": {
    "mode": "all",         // "off" / "non-main" / "all"
    "scope": "session",    // "agent" / "session" / "shared"
    "workspaceAccess": "ro", // "none" / "ro"（只读）/ "rw"（读写）
    "docker": {
      "network": "bridge",  // 避免 "host" 或 "container:*"
      "dangerouslyAllowContainerNamespaceJoin": false
    }
  }
}
```

- 主会话（`main`）：默认主机直接执行，无沙箱开销
- DM/Group 会话：推荐 `non-main` 沙箱模式
- Ephemeral 容器：每次执行创建，执行后销毁（减少爆炸半径）

#### 文件系统访问控制

```json5
{
  "tools": {
    "fs": { "workspaceOnly": true },  // 文件工具仅限 workspace 目录
    "exec": {
      "applyPatch": { "workspaceOnly": true }
    }
  }
}
```

#### 凭证存储路径

| 组件 | 路径 |
|------|------|
| WhatsApp 会话 | `~/.openclaw/credentials/whatsapp/<accountId>/creds.json` |
| Telegram Bot Token | 配置/环境变量或 `channels.telegram.tokenFile` |
| Discord/Slack Token | 配置/环境变量或 SecretRef |
| DM 配对 Allowlist | `~/.openclaw/credentials/<channel>-allowFrom.json` |
| 模型 API Keys | `~/.openclaw/agents/<agentId>/agent/auth-profiles.json` |
| 会话转录 | `~/.openclaw/agents/<agentId>/sessions/*.jsonl` |
| 文件密钥 | `~/.openclaw/secrets.json` |

文件权限建议：`~/.openclaw` 目录 `700`，配置文件 `600`。

#### mDNS 发现加固

Bonjour 默认在 5353 端口广播运行信息，可能暴露文件系统路径和 SSH 可用性：

```json5
{
  "discovery": {
    "mdns": {
      "mode": "minimal" // 或 "off" 完全禁用
    }
  }
}
```

#### 安全审计命令

```bash
openclaw security audit             # 基础检查
openclaw security audit --deep      # 深度检查
openclaw security audit --fix       # 自动修复
openclaw security audit --json      # JSON 格式输出
```

#### SecretRef 系统

避免在配置中硬编码密钥，使用环境变量引用：

```json5
{
  "gateway": {
    "auth": {
      "token": { "$env": "OPENCLAW_GATEWAY_TOKEN" }
    }
  }
}
```

---

### 4.9 Canvas / A2UI

#### Canvas 概述

Canvas 是一个**代理驱动的可视化工作空间**，允许 AI 代理动态渲染交互式 HTML/CSS/JS 界面，并接收用户的交互操作作为工具调用反馈。

- 默认端口：18793（可配置为与 Gateway 共享同一端口）
- macOS 路径：`~/Library/Application Support/OpenClaw/canvas/<session>/...`
- URL Scheme：`openclaw-canvas://<session>/<path>`

#### 工作原理

```
代理调用 canvas.update(html)
    ↓
Canvas 服务器接收 HTML，解析 A2UI 属性
    ↓
通过 WebSocket 推送给连接的客户端
    ↓
客户端渲染 HTML（包含交互元素）
    ↓
用户点击 → 触发 action 事件 → 转发给代理作为工具调用
```

#### 代理控制操作

通过 Gateway WebSocket 的 4 个主要操作控制 Canvas：

| 操作 | 说明 |
|------|------|
| 面板管理（show/hide） | 显示/隐藏 Canvas 面板 |
| 导航（navigate） | 跳转到本地 canvas 路径、`http(s)` URL 或 `file://` URL |
| JavaScript 执行（eval） | 在面板内执行 JS 代码 |
| 快照（snapshot） | 捕获当前可视状态为图片 |

CLI 命令：
```bash
openclaw nodes canvas present --node <id>
openclaw nodes canvas navigate --node <id> --url <url>
openclaw nodes canvas eval --node <id> --js "<script>"
openclaw nodes canvas snapshot --node <id>
```

#### A2UI 消息协议（v0.8）

A2UI 定义了 agent-to-UI 的消息规范，使用 **JSONL 格式**：

支持的服务端到客户端消息（当前实现 v0.8）：
- `beginRendering` — 启动渲染周期
- `surfaceUpdate` — 修改 UI 组件（组件树格式）
- `dataModelUpdate` — 更新底层数据模型
- `deleteSurface` — 删除一个 Surface 实例
- 注：`createSurface`（v0.9 新增）**尚未支持**（待确认）

示例消息：
```jsonl
{"surfaceUpdate":{"surfaceId":"main","components":[{"id":"root","usageHint":"h1","children":{"explicitList":[...]}}]}}
{"beginRendering":{"surfaceId":"main","root":"root"}}
```

#### 代理触发导航

Canvas 内的 JavaScript 可触发新代理运行：
```javascript
window.location.href = "openclaw://agent?message=<encoded-message>";
```
需要有效 authorization key，否则需要用户确认。

#### 多平台支持

| 平台 | 渲染方式 |
|------|----------|
| macOS App | 原生 WKWebView |
| iOS App | SwiftUI 组件包装 Canvas |
| Android | WebView |
| Web Browser | 内置 Canvas 宿主页面 |

#### 安全约束

- 目录遍历被阻止，文件必须在 session root 下
- 本地内容使用自定义 URL Scheme（不通过 loopback 服务器）
- 外部 URL 需要显式导航

---

### 4.10 自动化与调度

#### 三种触发机制对比

| 特性 | Heartbeat | Cron（主会话） | Cron（隔离会话） |
|------|-----------|--------------|--------------|
| 上下文 | 完整对话历史 | 通过事件注入 | 全新或自定义 |
| 模型灵活性 | 固定为主会话模型 | 固定 | 可覆盖 |
| 输出 | 无动作时抑制 | 出现在 heartbeat 提示 | 直接公告模式 |
| 历史影响 | 累积到主会话 | 累积到主会话 | 会话隔离 |

#### Heartbeat

- 默认间隔：30 分钟
- 在主会话中运行，共享完整对话历史
- 无需动作时返回 `HEARTBEAT_OK`，抑制通知
- 典型用途：邮件紧急扫描、日历监控（2 小时窗口）、后台任务完成检测

```json5
{
  "agents": {
    "defaults": {
      "heartbeat": {
        "every": "30m",
        "target": "last",
        "activeHours": { "start": "08:00", "end": "22:00" }
      }
    }
  }
}
```

#### Cron 定时任务

- 支持 5 或 6 字段表达式（含秒），支持时区
- 整点触发自动打散（±5 分钟确定性偏移）
- 两种会话类型：`main`（主会话事件注入）或 `isolated`（隔离新会话）

```bash
openclaw cron add \
  --name "Morning briefing" \
  --cron "0 7 * * *" \
  --tz "America/New_York" \
  --session isolated \
  --model opus \
  --announce \
  --channel whatsapp
```

#### Webhooks

- 允许外部服务触发代理运行
- 典型集成：Gmail Pub/Sub（实时邮件处理，无需轮询）、GitHub 事件等

#### Hooks（内部事件钩子）

TypeScript 处理器，在以下事件触发：
- `command:new` / `command:reset` / `command:stop`
- `agent:bootstrap`
- `gateway:startup`

#### Agent-to-Agent 通信工具

| 工具 | 功能 |
|------|------|
| `sessions_list` | 发现活跃会话 |
| `sessions_send` | 向另一个会话发送消息（含 announce/skip 选项） |
| `sessions_history` | 获取会话对话记录 |
| `sessions_spawn` | 以程序方式创建新会话 |

子 Agent（Sub-Agent）约束：
- 不支持嵌套（无 sessions_spawn 权限）
- 工具集受限（移除会话管理工具）
- 并发 Lane 最大 8 个
- 立即返回（异步执行），通过公告通知结果（包含状态、运行时、tokens、费用）

---

### 4.11 多 Agent 路由

#### 绑定优先级（从高到低）

```
1. 精确 Peer 匹配（具体 DM 或群组 ID）
2. parentPeer 匹配（线程继承）
3. guildId / teamId（Discord 服务器、Slack 工作区）
4. accountId（特定 Channel 登录账号）
5. 默认 Agent 回退
```

#### 配置示例

```json5
{
  "agents": {
    "mapping": {
      "group:discord:123456": {
        "workspace": "/agents/discord-agent",
        "model": "gpt-4o",
        "overrides": { "tools.profile": "coding" }
      },
      "dm:telegram:*": {
        "workspace": "/agents/telegram-agent",
        "model": "claude-opus",
        "sandbox": "non-main"
      }
    }
  }
}
```

每个 Agent 维护：
- 独立 `agentId` 和 workspace 目录
- 独立的 Session 存储（防止上下文泄漏）
- 独立的 `auth-profiles.json`（各自的 API Keys）
- 独立的工具策略

---

### 4.12 伴侣应用

#### macOS App（OpenClaw.app）

- **类型**：原生 SwiftUI 菜单栏应用
- **功能**：
  - 菜单栏生命周期管理（Start/Stop/Restart Gateway）
  - 内嵌 WebChat 界面
  - Voice Wake 唤醒词检测（本地处理，通过 Swabble 守护进程）
  - Push-to-Talk 悬浮层
  - Debug 工具
  - SSH Tunnel 支持（远程 Gateway 访问）
  - Node 模式（设备本地操作执行）
- **安装为 LaunchAgent**：系统启动时自动运行 Gateway
- **Canvas 渲染**：使用 WKWebView 原生渲染

#### iOS Node App

- **连接方式**：WebSocket（设备码或手动配对）、Bonjour 本地发现
- **声明 `role: "node"`**
- **主要 Tab**：Connect（连接）、Chat（对话）、Voice（语音）
- **能力（Capabilities）**：
  - Canvas（WKWebView 渲染）
  - 相机（拍照/录像）
  - 屏幕录制
  - Voice Wake 唤醒词
- **Share Extension** 和 Activity Widget

#### Android Node App

- **连接方式**：手动设置或 QR 码扫描配对
- **主要 Tab**：Connect、Chat、Voice
- **能力**：
  - Canvas（WebView 渲染）
  - 相机/屏幕录制
  - 设备命令：通知（Notifications）、位置（Location）、SMS、照片、联系人、日历
- **多 ABI 支持**：arm64-v8a、x86_64

#### Windows Node

- **仓库**：`openclaw/openclaw-windows-node`
- 系统托盘集成
- PowerToys 兼容
- 功能相对有限（相比 macOS 伴侣应用）

#### 语音功能

- **Voice Wake**（macOS/iOS/Android）：常开唤醒词检测，`"Hey OpenClaw"`
- **Talk Mode**（Android）：连续语音输入，含打断检测
- **TTS**：ElevenLabs（主要），系统 TTS（回退）
- **音频转写**：本地（Swabble）或远程（ElevenLabs API）

---

## 5. 技术栈

### 5.1 主要语言与运行时

| 组件 | 语言/运行时 |
|------|-----------|
| Gateway（核心） | TypeScript，Node.js 24（推荐）或 22.16+ |
| macOS App | Swift（SwiftUI） |
| iOS App | Swift（SwiftUI） |
| Android App | Kotlin/Java（待确认） |
| 开发时运行 TS | tsx（TypeScript 直接执行） |
| 可选替代运行器 | Bun |

### 5.2 包管理与构建

| 工具 | 用途 |
|------|------|
| pnpm | 主要包管理器（Monorepo 工作区） |
| pnpm-workspace.yaml | Monorepo 工作区配置 |
| tsdown | TypeScript 编译到 `dist/` |
| vitest | 测试框架（多配置：unit/integration/e2e/gateway/extensions） |
| oxlint | Linter |
| oxfmt | 格式化工具 |
| prettier | 代码格式化 |
| shellcheck | Shell 脚本检查 |
| swiftlint / swiftformat | iOS/macOS 代码风格 |
| jscpd | 代码重复检测 |
| detect-secrets | 密钥扫描 |
| markdownlint | Markdown 规范检查 |

### 5.3 核心依赖库

| 库 | 用途 |
|----|------|
| `ws` | WebSocket 服务器实现 |
| `@sinclair/typebox` | JSON Schema 代码生成（TypeBox） |
| `ajv` | JSON Schema 运行时校验 |
| `zod` | 配置 Schema 验证 |
| `json5` | 配置文件解析（支持注释的 JSON） |
| `commander.js` | CLI 实现 |
| `@web/lit` | Web UI 组件（Lit-based Web Components） |
| `@mariozechner/pi-coding-agent` | Agent Runtime（Pi SDK） |
| `baileys` | WhatsApp Web 协议客户端 |
| `grammy` | Telegram Bot API 客户端 |
| `discord.js` | Discord API 客户端 |
| `@slack/bolt` | Slack Bot SDK |
| `sqlite-vec` | SQLite 向量搜索扩展 |
| `vitest` | 测试框架 |
| `tsdown` | TypeScript 打包 |

### 5.4 AI Provider 支持

| Provider | 模型示例 | 集成方式 |
|---------|---------|---------|
| Anthropic | Claude Opus 4.5/4.6、Claude 3.5 Sonnet | API Key / OAuth |
| OpenAI | GPT-4o、Codex、o3 等 | API Key / OAuth |
| Google | Gemini 1.5 Pro/Flash、Gemini 2.0 | API Key |
| Minimax | MiMo-V2-Flash 等 | API Key |
| Moonshot | Kimi K2.5 等 | API Key |
| Xiaomi | MiMo-V2-Flash | API Key |
| Ollama/本地 | GGUF 格式模型 | 本地端点 |
| 自定义 Provider | 通过插件扩展 | 插件注册 |

推荐模型（官方）：
- 工具密集型代理：**Claude Opus 4.5/4.6**（提示注入抵抗力更强）
- 轻量任务：更小模型 + 只读工具 + 严格 allowlist

### 5.5 部署相关

| 工具/平台 | 用途 |
|---------|------|
| Docker / Podman | 沙箱执行、标准化部署 |
| docker-compose.yml | 本地开发环境 |
| Nix / NixOS | 声明式配置部署 |
| Tailscale | 安全远程访问（Serve/Funnel 两种模式） |
| systemd | Linux 守护进程 |
| launchd | macOS 守护进程 |
| Fly.io | fly.toml 容器云部署 |
| SSH Tunnel | 远程 Gateway 访问替代方案 |

---

## 6. 消息协议详解

### 6.1 完整握手序列

```
客户端建立 WebSocket 连接
    ↓
服务端推送 challenge（connect.challenge 事件）
    ↓
客户端计算签名，发送 connect 请求（第一帧）
    ↓
服务端验证：协议版本 + 认证 + 设备 ID
    ↓
成功：服务端推送 hello-ok（含 deviceToken、role、scopes）
失败：服务端推送 hello-err（含错误代码和恢复建议）
    ↓
客户端收到初始状态推送（health 快照、presence 等）
    ↓
正常 RPC 通信
```

### 6.2 RPC 调用格式

```json
// 请求
{
  "type": "req",
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "method": "agent.send",
  "params": {
    "sessionKey": "agent:default:telegram:dm:123456789",
    "message": "Hello, what's the weather today?",
    "images": []
  }
}

// 成功响应
{
  "type": "res",
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "ok": true,
  "payload": {
    "runId": "run_abc123",
    "queued": true
  }
}

// 错误响应
{
  "type": "res",
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "ok": false,
  "error": {
    "code": "SESSION_NOT_FOUND",
    "message": "Session not found: agent:default:telegram:dm:123456789",
    "details": { "sessionKey": "agent:default:telegram:dm:123456789" }
  }
}
```

### 6.3 Tool Streaming 格式

Agent 执行过程中，以 EventFrame 流式推送：

```json
// 工具执行开始
{
  "type": "event",
  "event": "agent",
  "payload": {
    "type": "tool_execution_start",
    "runId": "run_abc123",
    "toolName": "exec",
    "toolInput": { "command": "ls -la /tmp" }
  },
  "seq": 42
}

// 工具执行结果
{
  "type": "event",
  "event": "agent",
  "payload": {
    "type": "tool_execution_end",
    "runId": "run_abc123",
    "toolName": "exec",
    "toolOutput": "total 48\ndrwxrwxrwt ...",
    "durationMs": 123
  },
  "seq": 43
}

// 文本流式片段
{
  "type": "event",
  "event": "agent",
  "payload": {
    "type": "message_update",
    "runId": "run_abc123",
    "delta": "The files in /tmp are:"
  },
  "seq": 44
}
```

### 6.4 认证失败错误代码

| 错误代码 | 说明 |
|---------|------|
| `DEVICE_AUTH_NONCE_REQUIRED` | 需要提供 nonce |
| `DEVICE_AUTH_NONCE_MISMATCH` | nonce 不匹配 |
| `DEVICE_AUTH_SIGNATURE_INVALID` | 签名无效 |
| `DEVICE_AUTH_DEVICE_ID_MISMATCH` | Device ID 不匹配 |

响应中包含恢复建议字段：`canRetryWithDeviceToken`、`recommendedNextStep`

### 6.5 exec 审批流程

```json
// 服务端广播审批请求
{
  "type": "event",
  "event": "exec.approval.requested",
  "payload": {
    "approvalId": "approval_xyz",
    "sessionKey": "...",
    "systemRunPlan": {
      "argv": ["rm", "-rf", "/tmp/build"],
      "cwd": "/workspace",
      "rawCommand": "rm -rf /tmp/build"
    }
  }
}

// 客户端（持有 operator.approvals scope）审批
{
  "type": "req",
  "id": "...",
  "method": "exec.approval.resolve",
  "params": {
    "approvalId": "approval_xyz",
    "decision": "allow"  // 或 "deny"
  }
}
```

---

## 7. Channel 集成详情

### 7.1 各 Channel 接入方式

| Channel | 认证方式 | 群组支持 | 媒体支持 |
|---------|---------|---------|---------|
| WhatsApp（Baileys） | QR 码扫描 | 是 | 图片/音频/视频 |
| Telegram（grammY） | Bot Token | 是（包含论坛话题） | 完整媒体 |
| Discord（discord.js） | Bot Token + OAuth | 是（Guild 级别） | 图片/文件 |
| Slack（Bolt） | App Token + Bot Token | 是（Channel 级别） | 文件/图片 |
| Google Chat | Service Account | 是 | 图片 |
| Signal（signal-cli） | 电话号码注册 | 是 | 图片/文件 |
| iMessage/BlueBubbles | BlueBubbles Server | 是 | 图片/视频 |
| Microsoft Teams | Azure Bot | 是 | 文件/图片 |
| Matrix | 服务器 URL + Token | 是 | 媒体 |
| WebChat | 内置（无需额外认证） | 否 | 图片 |

### 7.2 群组规则配置

```json5
{
  "channels": {
    "whatsapp": {
      "dmPolicy": "pairing",           // DM 策略
      "allowFrom": ["1234567890@s.whatsapp.net"],  // DM 允许列表
      "groups": {
        "*": {                          // 默认群组规则
          "requireMention": true,       // 必须 @bot
          "groupAllowFrom": ["*"],      // 群组发送者过滤
          "tools": {
            "deny": ["exec", "gateway"]  // 群组内禁用的工具
          }
        },
        "120363000000000000@g.us": {    // 特定群组覆盖规则
          "requireMention": false,      // 此群无需 @mention
          "toolsBySender": {
            "id:1234567890@s.whatsapp.net": {
              "allow": ["exec"]         // 特定成员允许 exec
            }
          }
        }
      }
    },
    "telegram": {
      "dmPolicy": "pairing",
      "groups": {
        "-100123456789": {
          "requireMention": true
        }
      }
    },
    "discord": {
      "guilds": {
        "123456789": {
          "channels": ["general", "bot-commands"]  // 允许的频道
        }
      }
    }
  }
}
```

### 7.3 消息分块（Chunking）配置

```json5
{
  "channels": {
    "telegram": {
      "chunking": {
        "mode": "length",    // "length" 或 "newline"
        "maxLength": 4096
      }
    },
    "discord": {
      "chunking": {
        "mode": "length",
        "maxLength": 2000
      }
    },
    "whatsapp": {
      "chunking": {
        "mode": "newline"    // WhatsApp 按段落分块
      }
    }
  }
}
```

### 7.4 Broadcast Groups（广播组）

允许同一条入站消息触发多个 Agent 响应：

```json5
{
  "channels": {
    "whatsapp": {
      "groups": {
        "120363000000000000@g.us": {
          "broadcast": true,            // 启用广播
          "broadcastAgents": ["agent1", "agent2"]  // 目标 Agent 列表
        }
      }
    }
  }
}
```

### 7.5 群组 Session Key 特殊规则

- Telegram 论坛话题：`agent:<agentId>:telegram:group:<id>:topic:<threadId>`
- Discord 线程：`parentPeer` 匹配父频道或线程 ID
- 群组 Session 跳过 Heartbeat 机制

---

## 8. 部署与运维

### 8.1 安装方式

**推荐方式（NPM 全局安装）：**
```bash
npm install -g openclaw@latest
openclaw onboard --install-daemon
```

**从源码安装（开发模式）：**
```bash
git clone https://github.com/openclaw/openclaw.git
cd openclaw
pnpm install
pnpm ui:build
pnpm gateway:watch    # 开发模式（支持热重载）
pnpm build            # 生产构建
```

**容器化安装：**
```bash
docker compose up -d  # 使用 docker-compose.yml
```

**包管理器选择：**
- `pnpm`（首选，性能最佳）
- `npm`
- `bun`（可选替代）

### 8.2 onboard 向导

`openclaw onboard` 引导以下配置：
- Gateway 初始化（端口、绑定地址、认证）
- Workspace 配置
- Channel 认证（QR 码扫描等）
- Skill 安装
- Daemon 注册（systemd/launchd）

### 8.3 配置文件格式

**主配置文件**：`~/.openclaw/openclaw.json`（实为 JSON5，支持注释）

```json5
{
  // Gateway 配置
  "gateway": {
    "bind": "loopback",                    // loopback / lan / tailnet / custom
    "port": 18789,
    "auth": {
      "mode": "token",                     // token / password / trusted-proxy
      "token": { "$env": "OPENCLAW_GATEWAY_TOKEN" }
    },
    "tailscale": {
      "mode": "serve"                      // off / serve / funnel
    },
    "trustedProxies": ["127.0.0.1"],
    "tls": {
      "fingerprint": "SHA256:..."          // 可选证书指纹固定
    }
  },

  // Session 配置
  "session": {
    "dmScope": "per-channel-peer"          // main / per-peer / per-channel-peer
  },

  // Agent 默认配置
  "agents": {
    "defaults": {
      "heartbeat": { "every": "30m" },
      "sandbox": {
        "mode": "non-main",
        "workspaceAccess": "ro"
      },
      "compaction": {
        "memoryFlush": { "enabled": true }
      }
    }
  },

  // Channel 配置
  "channels": {
    "whatsapp": {
      "dmPolicy": "pairing",
      "groups": {
        "*": { "requireMention": true }
      }
    }
  },

  // 工具策略
  "tools": {
    "profile": "messaging",                // coding / assistant / messaging / strict
    "deny": ["gateway", "cron"],
    "fs": { "workspaceOnly": true },
    "exec": { "security": "ask" }          // deny / ask / allow
  },

  // Skills 配置
  "skills": {
    "entries": { ... },
    "load": { "extraDirs": [] }
  },

  // Memory 配置
  "memorySearch": {
    "store": { "path": "~/.openclaw/memory/{agentId}.sqlite" }
  }
}
```

**SecretRef 格式：**
```json5
{ "$env": "ENV_VAR_NAME" }              // 环境变量引用
{ "source": "file", "path": "/secret" } // 文件引用
```

### 8.4 Daemon 管理

```bash
# 安装为系统 Daemon
openclaw onboard --install-daemon

# 命令行操作
openclaw gateway              # 前台启动
openclaw gateway --port 8081  # 自定义端口
openclaw gateway --verbose    # 详细日志

# 后台 Daemon
openclaw daemon install       # 安装 Daemon（systemd/launchd）
openclaw daemon start
openclaw daemon stop
openclaw daemon restart
```

### 8.5 远程访问方案

**方案 1：Tailscale Serve（推荐）**
```json5
{
  "gateway": {
    "bind": "loopback",              // 强制 loopback
    "tailscale": { "mode": "serve" } // 仅 tailnet 内可访问
  }
}
```
访问地址：`https://vps.tailnet.ts.net`

**方案 2：Tailscale Funnel（公网访问）**
```json5
{
  "gateway": {
    "tailscale": { "mode": "funnel" } // 公网 HTTPS
    // 注意：Funnel 模式必须配置密码认证
  }
}
```

**方案 3：SSH Tunnel**
```bash
# 在本地机器上执行，将本地 18789 映射到远程 Gateway 的 18789
ssh -N -L 18789:127.0.0.1:18789 user@remote-server
```

**方案 4：Fly.io 容器部署**
- 使用 `fly.toml` 配置
- Fly.io 提供 TLS 终止
- 需要强认证（因为面向公网）

### 8.6 健康检查

```bash
openclaw doctor                    # 诊断配置与连接问题
openclaw doctor --fix              # 自动修复
openclaw security audit            # 安全配置审计
```

HTTP 健康端点：
- `/health` — 健康状态
- `/ready` — 就绪状态（容器编排兼容）

### 8.7 更新与版本管理

三个发布渠道：
- **Stable**：语义化版本（`vYYYY.M.D`）
- **Beta**：预发布候选（`vYYYY.M.D-beta.N`）
- **Dev**：滚动 `main` 分支

```bash
openclaw update --channel stable   # 切换到稳定版
openclaw update --channel beta     # 切换到 Beta
openclaw update --channel dev      # 切换到开发版
```

### 8.8 日志

```bash
tail -f /tmp/openclaw/openclaw-YYYY-MM-DD.log
```

### 8.9 环境变量

| 变量 | 说明 |
|------|------|
| `OPENCLAW_GATEWAY_TOKEN` | Gateway 认证 Token |
| `OPENCLAW_GATEWAY_PASSWORD` | Gateway 密码（prefer env var） |
| `OPENCLAW_STATE_DIR` | 自定义状态目录（默认 `~/.openclaw`） |

---

## 9. 代码仓库结构

### 9.1 主仓库目录结构（`openclaw/openclaw`，TypeScript Monorepo）

```
openclaw/
├── .agent/workflows/       # Agent 工作流定义
├── .agents/                # Agent 配置与路由逻辑
├── .github/                # GitHub Actions CI/CD
├── .pi/                    # Pi Agent 运行时实现
├── .vscode/                # VSCode 工作区设置
├── apps/                   # 伴侣应用
│   ├── macos/              # macOS SwiftUI App
│   ├── ios/                # iOS Node App
│   └── android/            # Android Node App
├── assets/                 # 静态资源与品牌物料
├── docs/                   # Markdown 文档
├── extensions/             # 插件/扩展系统
│   ├── telegram/           # Telegram Channel 插件
│   ├── discord/            # Discord Channel 插件
│   ├── slack/              # Slack Channel 插件
│   ├── whatsapp/           # WhatsApp Channel 插件
│   └── ...                 # 其他 21+ Channel 插件
├── git-hooks/              # Git 钩子
├── packages/               # 共享 npm 包
├── patches/                # pnpm 依赖补丁
├── scripts/                # 构建与工具脚本
├── skills/                 # 内置 Skills
│   ├── canvas/SKILL.md     # Canvas 技能
│   └── ...                 # 其他内置技能
├── src/                    # Gateway 核心 TypeScript 源码
│   ├── gateway/
│   │   ├── server.impl.ts  # Gateway 生命周期与插件初始化
│   │   └── protocol/
│   │       ├── schema.ts   # PROTOCOL_VERSION = 3，核心类型
│   │       └── schema/
│   │           ├── protocol-schemas.ts  # ~180+ RPC 方法注册表
│   │           ├── agent.js
│   │           ├── agents-models-skills.js
│   │           ├── channels.js
│   │           ├── config.js
│   │           ├── cron.js
│   │           ├── devices.js
│   │           ├── exec-approvals.js
│   │           ├── frames.js
│   │           ├── logs-chat.js
│   │           ├── nodes.js
│   │           ├── sessions.js
│   │           └── ...
│   ├── agents/
│   │   └── piembeddedrunner.ts  # Pi Agent 嵌入式执行器
│   ├── plugin-sdk/              # 插件 SDK（Channel 接口等）
│   └── plugins/
│       └── loader.ts            # 插件动态加载器
├── test/                   # 测试套件
│   ├── unit/
│   ├── e2e/
│   ├── integration/
│   └── ...
├── ui/                     # Web UI
│   ├── control-ui/         # 控制台 UI
│   ├── webchat/            # WebChat 界面
│   └── canvas-host/        # Canvas 宿主页面
├── vendor/
│   └── a2ui/               # A2UI Canvas 框架
├── Dockerfile*             # Docker 镜像（sandbox/browser/common）
├── docker-compose.yml      # 本地开发环境
├── fly.toml                # Fly.io 部署配置
├── openclaw.mjs            # CLI 入口点
├── package.json            # 根 Monorepo 清单
├── pnpm-workspace.yaml     # Monorepo 工作区配置
├── tsconfig.json           # TypeScript 配置
├── vitest.unit.config.ts   # 单元测试配置
├── vitest.e2e.config.ts    # E2E 测试配置
├── vitest.config.ts        # 集成测试配置
├── vitest.extensions.config.ts
├── vitest.gateway.config.ts
└── vitest.live.config.ts
```

### 9.2 关键源文件索引

| 文件路径 | 职责 |
|---------|------|
| `src/gateway/server.impl.ts` | Gateway 核心：生命周期、插件初始化 |
| `src/gateway/protocol/schema.ts` | 协议版本（`PROTOCOL_VERSION=3`）、核心 TypeBox 类型 |
| `src/gateway/protocol/schema/protocol-schemas.ts` | 全部 ~180+ RPC 方法的 Schema 注册表 |
| `src/agents/piembeddedrunner.ts` | Pi Agent 嵌入执行器，`runEmbeddedPiAgent()` |
| `src/plugin-sdk/` | 插件 SDK，Channel 接口定义 |
| `src/plugins/loader.ts` | 基于发现的插件加载器 |
| `vendor/a2ui/` | A2UI Canvas 渲染框架 |
| `docs/pi.md` | Pi Agent 集成文档 |
| `skills/canvas/SKILL.md` | Canvas 技能定义 |
| `openclaw.mjs` | CLI 入口（Commander.js） |

---

## 10. 官方组织仓库列表

`github.com/orgs/openclaw` 下的 23 个公开仓库：

| 仓库名 | 说明 |
|--------|------|
| `openclaw/openclaw` | 核心项目（TypeScript，328k stars） |
| `openclaw/clawhub` | 技能目录服务（Skill 注册表网站） |
| `openclaw/skills` | clawhub.com 所有技能版本归档 |
| `openclaw/lobster` | Workflow Shell：typed local-first 宏引擎，将技能/工具组合为流水线 |
| `openclaw/openclaw-windows-node` | Windows 伴侣套件（系统托盘 + PowerToys） |
| `openclaw/openclaw-ansible` | 自动化部署，含 Tailscale VPN + UFW 防火墙 + Docker |
| `openclaw/nix-openclaw` | Nix 包和模块系统集成 |
| `openclaw/clawdinators` | NixOS 基础设施模块（CLAWTINATOR 主机） |
| `openclaw/community` | Discord 服务器策略与文档 |
| `openclaw/openclaw.ai` | 官方网站（Astro 框架） |
| `openclaw/casa` | Swift 项目，为 Clawdbot 暴露家庭基础设施功能 |
| `openclaw/acpx` | 无头 CLI 客户端，用于 Agent Client Protocol 会话 |
| `openclaw/clawgo` | Go 语言实现的 Clawd Node |
| `openclaw/multipass` | 测试消息 Channel 的 CLI 工具 |
| `openclaw/hermit` | TypeScript 工具项目 |
| `openclaw/nix-steipete-tools` | Nix 工具 |
| `openclaw/homebrew-tap` | Homebrew 安装源 |
| `openclaw/butter.bot` | 辅助 Bot |
| `openclaw/flawd-bot` | 辅助 Bot |
| `openclaw/.github` | 组织级 GitHub 配置 |
| `openclaw/trust` | 信任与安全相关 |
| `openclaw/voice-community` | 语音社区 |

**社区生态仓库（非官方）：**
- `VoltAgent/awesome-openclaw-skills`：5,400+ 技能精选集
- `LeoYeAI/openclaw-master-skills`：339+ 最佳技能，每周更新
- `grp06/openclaw-studio`：Web 仪表板，连接 Gateway 管理 Agent
- `shareAI-lab/claw0`：从零构建 claw-AI Agent 的学习项目

---

## 11. 项目统计与社区

### 11.1 GitHub 统计（截至 2026-03-22）

| 指标 | 数值 |
|------|------|
| Stars | 328,000+ |
| Forks | 63,700+ |
| Contributors | 600+ |
| Open Issues + PRs | 5,000+ |
| Commits | 20,812+ |
| ClawHub 社区技能 | 13,729+ |
| 支持的 Channel 数 | 21+ |

### 11.2 赞助商

- **OpenAI**（主赞助，Steinberger 加入后）
- **Vercel**
- **Blacksmith**
- **Convex**

### 11.3 发布版本格式

版本号：`vYYYY.M.D`（例如 `v2026.3.2`）

### 11.4 社区渠道

- Discord：`discord.gg/clawd`
- GitHub Discussions：主要技术讨论
- ClawHub：技能注册与分享

---

## 12. 参考资料来源

本报告综合了以下资源的信息，按重要性排列：

### 官方文档与资源

1. [OpenClaw 官方网站](https://openclaw.ai/) — 产品主页
2. [Introducing OpenClaw — 官方博客](https://openclaw.ai/blog/introducing-openclaw) — 功能介绍
3. [OpenClaw 官方文档](https://docs.openclaw.ai) — 文档主页
4. [Gateway Architecture — 官方文档](https://docs.openclaw.ai/concepts/architecture) — 架构详解
5. [Gateway Protocol — 官方文档](https://docs.openclaw.ai/gateway/protocol) — WebSocket 协议
6. [Security — 官方文档](https://docs.openclaw.ai/gateway/security) — 安全模型
7. [Skills — 官方文档](https://docs.openclaw.ai/tools/skills) — Skills 系统
8. [Memory — 官方文档](https://docs.openclaw.ai/concepts/memory) — 记忆系统
9. [Canvas — 官方文档](https://docs.openclaw.ai/platforms/mac/canvas) — Canvas/A2UI
10. [Cron vs Heartbeat — 官方文档](https://docs.openclaw.ai/automation/cron-vs-heartbeat) — 自动化调度
11. [Pi Integration Architecture — 官方文档](https://docs.openclaw.ai/pi) — Pi Agent 集成
12. [Groups — 官方文档](https://docs.openclaw.ai/channels/groups) — 群组配置
13. [GitHub 主仓库](https://github.com/openclaw/openclaw) — 源码与 README
14. [GitHub 官方组织](https://github.com/orgs/openclaw/repositories) — 所有仓库

### 深度技术分析

15. [DeepWiki — openclaw/openclaw](https://deepwiki.com/openclaw/openclaw) — 代码库 Wiki
16. [DeepWiki — Gateway](https://deepwiki.com/openclaw/openclaw/2-gateway) — Gateway 深度分析
17. [DeepWiki — Architecture Deep Dive](https://deepwiki.com/openclaw/openclaw/15.1-architecture-deep-dive) — 架构深度分析
18. [OpenClaw Architecture, Explained](https://ppaolo.substack.com/p/openclaw-system-architecture-overview) — 架构解析（第三方）
19. [Reference Architecture: OpenClaw (Early Feb 2026)](https://robotpaper.ai/reference-architecture-openclaw-early-feb-2026-edition-opus-4-6/) — 参考架构
20. [OpenClaw Architecture and Insights](https://navant.github.io/posts/openclaw-architecture-and-insights/) — 架构洞察

### 历史与背景

21. [From Clawdbot to Moltbot to OpenClaw (CNBC)](https://www.cnbc.com/2026/02/02/openclaw-open-source-ai-agent-rise-controversy-clawdbot-moltbot-moltbook.html) — 发展历史
22. [What is OpenClaw? History of ClawdBot & Moltbot (Taskade)](https://www.taskade.com/blog/moltbook-clawdbot-openclaw-history) — 历史详解
23. [Clawdbot, Moltbot, OpenClaw: Why the name changed twice](https://lumadock.com/blog/clawdbot-moltbot-openclaw-rebrand) — 改名历史
24. [Who is OpenClaw creator Peter Steinberger? (Fortune)](https://fortune.com/2026/02/19/openclaw-who-is-peter-steinberger-openai-sam-altman-anthropic-moltbook/) — 创始人背景

### 安全研究

25. [OpenClaw: Agentic AI in the wild — Architecture, adoption and emerging security risks (Acronis)](https://www.acronis.com/en/tru/posts/openclaw-agentic-ai-in-the-wild-architecture-adoption-and-emerging-security-risks/) — 安全风险分析
26. [OpenClaw security hardening guide (Nebius)](https://nebius.com/blog/posts/openclaw-security) — 安全加固指南
27. [Security Engineering for OpenClaw AI (PenLigent)](https://www.penligent.ai/hackinglabs/openclaw-ai-the-unbound-agent-security-engineering-for-openclaw-ai/) — 安全工程分析

### 技术博客

28. [How to Build a Custom Agent Framework with PI (Nader Dabit)](https://nader.substack.com/p/how-to-build-a-custom-agent-framework) — Pi Agent 框架构建
29. [Local-First RAG: Using SQLite for AI Agent Memory (PingCAP)](https://www.pingcap.com/blog/local-first-rag-using-sqlite-ai-agent-memory-openclaw/) — 记忆系统 SQLite 实现
30. [Deploy OpenClaw on AWS or Hetzner with Pulumi and Tailscale (Pulumi Blog)](https://www.pulumi.com/blog/deploy-openclaw-aws-hetzner/) — 云部署指南
31. [OpenClaw + Tailscale: Your Always-On AI Agent](https://www.mager.co/blog/2026-02-22-openclaw-mac-mini-tailscale/) — Tailscale 集成指南

### 其他参考

32. [What is OpenClaw? (DigitalOcean)](https://www.digitalocean.com/resources/articles/what-is-openclaw) — 产品概述
33. [OpenClaw Explained (KDnuggets)](https://www.kdnuggets.com/openclaw-explained-the-free-ai-agent-tool-going-viral-already-in-2026) — 功能解释
34. [openclaw - npm](https://www.npmjs.com/package/openclaw) — NPM 包信息
35. [OpenClaw Gateway: Setup Guide (Meta Intelligence)](https://www.meta-intelligence.tech/en/insight-openclaw-gateway) — 网关设置指南
36. [OpenClaw Deploy Guide (Zeabur)](https://zeabur.com/templates/VTZ4FX) — 模板部署

---

*本文档基于 2026-03-22 时间点的公开信息整理，部分内部实现细节（标注"待确认"处）需要通过阅读源码进一步验证。*
