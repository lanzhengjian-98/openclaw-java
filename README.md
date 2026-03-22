# openclaw-java 🦞

OpenClaw 的 Java 实现 —— 你的个人 AI 助手，任意操作系统，任意平台。

将你喜欢的大模型（通义千问 / Anthropic Claude）接入 Telegram（更多渠道持续扩展），支持工具调用、持久化会话、技能插件和 WebSocket 网关，打包为单一可执行 JAR。

---

## 功能特性

- **多模型支持**：通义千问（阿里百炼 DashScope）和 Anthropic Claude，配置文件一键切换
- **Telegram 渠道**：长轮询 Bot，支持 MarkdownV2 格式化和超长消息自动分段
- **工具调用**：内置 `read_file`、`write_file`、`bash`、`memory_save`，可扩展
- **技能系统**：Markdown 文件定义的提示词片段，支持热重载
- **持久化会话**：每个用户的对话历史独立存储在 `~/.openclaw/sessions/`
- **长期记忆**：记忆片段自动注入每次对话的系统提示词
- **WebSocket 网关**：RPC 控制面板，默认监听 `ws://127.0.0.1:18790`
- **DM 策略**：`open` / `allowlist` / `closed` 三种访问控制模式
- **Java 21 虚拟线程**：每个 Agent 对话轮次运行在独立虚拟线程上

---

## 环境要求

| 依赖 | 版本 |
|------|------|
| JDK  | 21+  |
| Maven | 3.8+ |
| Telegram Bot Token | 从 [@BotFather](https://t.me/BotFather) 获取 |
| 大模型 API Key | 阿里百炼 或 Anthropic |

---

## 快速开始

### 1. 克隆并构建

```bash
git clone https://github.com/your-username/openclaw-java.git
cd openclaw-java
mvn package -DskipTests
```

构建产物：

```
target/openclaw-java-0.1.0-SNAPSHOT-shaded.jar
```

### 2. 创建配置文件

项目根目录提供了 `openclaw.yml.example` 作为配置模板，复制后填入你的密钥即可：

```bash
cp openclaw.yml.example openclaw.yml
```

也可以放到用户目录（推荐，避免误提交）：

```bash
mkdir -p ~/.openclaw
cp openclaw.yml.example ~/.openclaw/openclaw.yml
```

然后编辑 `openclaw.yml`，填入你的 API Key 和 Bot Token。完整示例：

```yaml
agent:
  provider: "qwen"          # qwen | anthropic
  model: "qwen3.5-plus"     # 使用的模型名称
  historyLimit: 40
  maxTokens: 4096
  basePrompt: |
    你是 Claw，一个好用的个人 AI 助手。
    回答简洁、准确、有思考性。
    使用工具时，优先选择步骤最少的方案。

llm:
  qwen:
    apiKey: "sk-xxxxxxxxxxxxxxxxxxxxxxxx"
    baseUrl: "https://dashscope.aliyuncs.com/compatible-mode/v1"
  anthropic:
    apiKey: "${ANTHROPIC_API_KEY}"   # 也可以用环境变量

channels:
  telegram:
    enabled: true
    botToken: "123456789:AAxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
    dmPolicy: "open"        # open | allowlist | closed
    allowlist: []           # dmPolicy=allowlist 时填写允许的 Telegram 用户 ID

gateway:
  host: "127.0.0.1"
  port: 18790
```

也可以不写 YAML，直接导出环境变量：

```bash
export DASHSCOPE_API_KEY=sk-xxxxxxxx
export TELEGRAM_BOT_TOKEN=123456789:AAxxxx
```

### 3. 启动

```bash
java -jar target/openclaw-java-0.1.0-SNAPSHOT-shaded.jar start
```

---

## 代理配置

如果你的网络环境需要通过代理才能访问 Telegram 或大模型 API（例如使用 Clash、V2Ray 或其他本地 HTTP 代理），需要通过 JVM 系统属性传入代理地址。

### 命令行启动

```bash
java \
  -Dhttps.proxyHost=127.0.0.1 \
  -Dhttps.proxyPort=7890 \
  -Dhttp.proxyHost=127.0.0.1 \
  -Dhttp.proxyPort=7890 \
  -jar target/openclaw-java-0.1.0-SNAPSHOT-shaded.jar start
```

将 `127.0.0.1:7890` 替换为你实际的代理地址和端口。

### IntelliJ IDEA 调试时配置代理

1. 打开菜单 **Run → Edit Configurations...**
2. 选择你的启动配置（或新建 **Application**，Main class 填 `io.openclaw.OpenClaw`）
3. 如果没有 VM options 输入框，点右上角 **Modify options → Add VM options** 展开
4. 在 **VM options** 中填入：

```
-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890
```

5. 点击 **Apply → OK**，正常运行或调试即可

> **说明**：Java 的 OkHttp 不会自动读取系统环境变量 `HTTP_PROXY` / `HTTPS_PROXY`，必须通过 JVM 系统属性（`-D` 参数）传入，否则 Telegram 长轮询会超时失败。

---

## 阿里百炼 Coding Plan

如果你使用阿里百炼的 Coding Plan，需要使用专用接入点：

```yaml
llm:
  qwen:
    apiKey: "sk-sp-xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
    baseUrl: "https://coding.dashscope.aliyuncs.com/v1"

agent:
  provider: "qwen"
  model: "qwen3.5-plus"
```

---

## 配置项说明

### `agent`

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `provider` | `qwen` | 大模型提供商：`qwen` 或 `anthropic` |
| `model` | `qwen3.5-plus` | 传给提供商的模型名称 |
| `thinkingLevel` | `medium` | 思考深度提示（依提供商而定） |
| `historyLimit` | `40` | 上下文中保留的最大对话轮数 |
| `maxTokens` | `4096` | 每次 LLM 响应的最大 token 数 |
| `basePrompt` | _(见默认配置)_ | 系统提示词前缀 |

### `llm`

| 配置项 | 说明 |
|--------|------|
| `qwen.apiKey` | DashScope API Key，可被环境变量 `DASHSCOPE_API_KEY` 覆盖 |
| `qwen.baseUrl` | 可选接入点，默认为 `https://dashscope.aliyuncs.com/compatible-mode/v1` |
| `anthropic.apiKey` | Anthropic API Key，可被环境变量 `ANTHROPIC_API_KEY` 覆盖 |

### `channels.telegram`

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `enabled` | `false` | 是否启用 Telegram 渠道 |
| `botToken` | — | BotFather 颁发的 Bot Token，可被 `TELEGRAM_BOT_TOKEN` 覆盖 |
| `dmPolicy` | `open` | `open`：所有人可私聊 · `allowlist`：仅白名单 · `closed`：禁止私聊 |
| `allowlist` | `[]` | 白名单 Telegram 用户 ID 列表（长整型） |

### `gateway`

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `host` | `127.0.0.1` | WebSocket 监听地址 |
| `port` | `18790` | WebSocket 监听端口 |
| `auth.token` | _(自动生成)_ | 网关客户端鉴权 Token，存储于 `~/.openclaw/token` |

### 环境变量优先级（始终覆盖 YAML）

| 环境变量 | 对应配置项 |
|----------|------------|
| `DASHSCOPE_API_KEY` | `llm.qwen.apiKey` |
| `ANTHROPIC_API_KEY` | `llm.anthropic.apiKey` |
| `TELEGRAM_BOT_TOKEN` | `channels.telegram.botToken` |
| `OPENCLAW_CONFIG` | 配置文件路径 |

---

## 内置工具

| 工具名 | 说明 |
|--------|------|
| `read_file` | 读取本地文件内容 |
| `write_file` | 向文件写入内容 |
| `bash` | 执行 Shell 命令 |
| `memory_save` | 将笔记持久化到长期记忆 |

---

## 技能（Skills）

技能是 Markdown 文件，用于向 Agent 的上下文注入提示词片段和工具使用提示。

将 `.md` 文件放入 `~/.openclaw/skills/`，修改后自动热重载（防抖 250ms）。

示例 `~/.openclaw/skills/weather.md`：

```markdown
---
name: weather
description: 查询当前天气
---

当用户询问天气时，使用 bash 工具调用 `curl wttr.in/{城市}?format=3`。
```

---

## 项目结构

```
src/main/java/io/openclaw/
├── OpenClaw.java               # 入口 & 启动装配
├── agent/                      # AgentRuntime、AgentContext、工具执行循环
├── channel/telegram/           # TelegramChannel、TelegramApiClient、DmPolicy
├── config/                     # YAML 配置加载与环境变量覆盖
├── gateway/                    # WebSocket RPC 服务端
├── llm/
│   ├── anthropic/              # Anthropic Claude 提供商（SSE 流式）
│   └── qwen/                   # 通义千问 / DashScope 提供商（OpenAI 兼容 SSE）
├── memory/                     # 长期记忆引擎
├── router/                     # MessageRouter、AgentReplyDispatcher
├── security/                   # Auth Token 管理
├── session/                    # 会话生命周期与持久化存储
├── skill/                      # 技能加载、解析、热重载
└── tool/                       # 工具注册表、策略、内置工具
```

---

## 开发

```bash
# 运行所有测试
mvn test

# 构建 fat JAR
mvn package -DskipTests

# 查看引导说明
java -jar target/openclaw-java-0.1.0-SNAPSHOT-shaded.jar onboard
```

---

## License

MIT
