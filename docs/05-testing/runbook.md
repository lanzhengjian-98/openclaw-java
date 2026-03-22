# OpenClaw Java — 运行手册

> 本文档说明如何构建、配置和运行 openclaw-java，以及如何进行实机联调测试。

---

## 快速开始

### 1. 前置要求

| 工具 | 最低版本 |
|------|----------|
| JDK  | 21       |
| Maven | 3.9+    |

### 2. 构建

```bash
# 编译 + 测试
mvn package

# 跳过测试直接打包
mvn package -DskipTests
```

产出：`target/openclaw-java-0.1.0-SNAPSHOT.jar`（含所有依赖的 fat JAR）

### 3. 运行

```bash
java -jar target/openclaw-java-0.1.0-SNAPSHOT.jar start
```

或者通过子命令：

```bash
# 显示帮助
java -jar target/openclaw-java-0.1.0-SNAPSHOT.jar --help

# 初始化引导（打印配置说明）
java -jar target/openclaw-java-0.1.0-SNAPSHOT.jar onboard

# 启动（指定配置文件）
java -jar target/openclaw-java-0.1.0-SNAPSHOT.jar start --config ~/.openclaw/openclaw.yml
```

---

## 配置

### 配置文件位置（优先级从高到低）

1. `--config <path>` CLI 参数指定的文件
2. `$OPENCLAW_CONFIG` 环境变量指向的文件
3. `~/.openclaw/openclaw.yml`（推荐位置）
4. JAR 内置默认配置（`src/main/resources/openclaw.yml`）

### 最小配置示例（使用 Qwen）

在 `~/.openclaw/openclaw.yml` 中写入：

```yaml
agent:
  provider: "qwen"
  model: "qwen-max"

llm:
  qwen:
    apiKey: "sk-xxxxxxxx"   # 或留空，使用 DASHSCOPE_API_KEY 环境变量

channels:
  telegram:
    enabled: true
    botToken: "1234567890:ABCxxxxxxxxxxx"  # 从 @BotFather 获取
    dmPolicy: "open"    # open | allowlist | closed
```

### 使用环境变量（推荐生产使用）

```bash
# Qwen（通义千问）
export DASHSCOPE_API_KEY="sk-xxxxxxxx"
export TELEGRAM_BOT_TOKEN="1234567890:ABCxxxxxxxxxxx"
java -jar openclaw-java-0.1.0-SNAPSHOT.jar start

# 或使用 Anthropic
export ANTHROPIC_API_KEY="sk-ant-xxxxxxxx"
export TELEGRAM_BOT_TOKEN="1234567890:ABCxxxxxxxxxxx"
java -jar openclaw-java-0.1.0-SNAPSHOT.jar start
```

### 支持的 LLM Provider

| provider | 环境变量 | 推荐模型 |
|----------|----------|----------|
| `qwen` | `DASHSCOPE_API_KEY` | `qwen-max`, `qwen-plus`, `qwen-turbo` |
| `anthropic` | `ANTHROPIC_API_KEY` | `claude-sonnet-4-6`, `claude-opus-4-6` |

### 完整配置参数说明

```yaml
gateway:
  host: "127.0.0.1"    # WebSocket 监听地址
  port: 18789          # WebSocket 监听端口
  auth:
    token: ""          # 空 = 自动生成；填写则启用令牌认证

agent:
  provider: "qwen"               # qwen | anthropic
  model: "qwen-max"              # 模型 ID，传给对应 provider
  historyLimit: 40               # 上下文保留的最近消息数
  maxTokens: 4096                # 单次 LLM 最大输出 token 数
  basePrompt: |                  # Agent 系统提示词
    You are Claw, a helpful personal AI assistant.
    Be concise, accurate, and thoughtful.

llm:
  qwen:
    apiKey: "${DASHSCOPE_API_KEY}"   # 支持 ${ENV_VAR} 占位符
  anthropic:
    apiKey: "${ANTHROPIC_API_KEY}"   # 支持 ${ENV_VAR} 占位符

channels:
  telegram:
    enabled: false
    botToken: "${TELEGRAM_BOT_TOKEN}"
    dmPolicy: "open"       # open=任何人 | allowlist=白名单 | closed=关闭
    allowlist:             # dmPolicy=allowlist 时生效
      - "123456789"        # Telegram 用户 ID（字符串）
      - "987654321"

skills:
  load:
    watch: true            # 监听技能目录变化（热重载）
    watchDebounceMs: 250
```

---

## Telegram Bot 配置步骤

1. 在 Telegram 中找到 **@BotFather**
2. 发送 `/newbot`，按提示填写 bot 名称和用户名
3. 获得 Bot Token（格式：`1234567890:ABCxxxxxxxxx`）
4. 写入配置或设置 `TELEGRAM_BOT_TOKEN` 环境变量
5. 将 `channels.telegram.enabled` 设为 `true`

### DM 策略说明

| dmPolicy | 行为 |
|----------|------|
| `open` | 任何 Telegram 用户均可与 bot 对话 |
| `allowlist` | 只有 `allowlist` 中列出的用户 ID 可以对话 |
| `closed` | 关闭所有私聊，bot 不响应任何 DM |

---

## 技能（Skills）

### 内置技能

| 技能名 | 功能 |
|--------|------|
| `echo` | 原样返回输入文本（测试用） |
| `system_time` | 返回当前系统时间 |

### 自定义 Markdown 技能

在以下目录放置 `.md` 文件（含 YAML frontmatter）：

- `~/.openclaw/skills/` — 全局用户技能（优先级 2）
- `.openclaw/skills/` — 项目本地技能（优先级 3，最高）

示例技能文件 `~/.openclaw/skills/weather.md`：

```markdown
---
name: weather
description: Check current weather for a location
requires_bin: curl
---

## Weather Tool

Use this skill when the user asks about weather.
Call the open-meteo API: https://api.open-meteo.com/v1/forecast?...
```

---

## 内置工具

Agent 运行时已注册以下工具供 LLM 调用：

| 工具名 | 功能 |
|--------|------|
| `read_file` | 读取本地文件内容 |
| `write_file` | 写入/追加本地文件 |
| `bash` | 执行 Shell 命令 |
| `memory_save` | 将内容保存到 `~/.openclaw/memory/` |

---

## 数据目录

所有运行时数据存储在 `~/.openclaw/`：

```
~/.openclaw/
├── openclaw.yml        # 用户配置
├── sessions/           # JSONL 会话历史（每个 session 一个文件）
├── memory/
│   ├── MEMORY.md       # 记忆索引
│   └── YYYY-MM-DD.md   # 每日记忆日志
└── skills/             # 用户自定义技能
```

---

## 开发调试

### 开启 DEBUG 日志

```bash
java -Dlogging.level=DEBUG -jar openclaw-java-0.1.0-SNAPSHOT.jar start
```

或在 `src/main/resources/logback.xml` 中修改 root level。

### 运行测试

```bash
# 全部测试
mvn test

# 单个测试类
mvn test -Dtest=TelegramChannelTest

# 单个 E2E 测试
mvn test -Dtest=E2ERoutingTest
```

---

## 架构快速参考

```
[Telegram] ──长轮询──▶ TelegramChannel
                              │ MessageCallback
                              ▼
                        MessageRouter
                         ├─ DmPolicy check
                         ├─ SessionKey 派生
                         └─ AgentRuntime.runTurn() ──虚拟线程──▶
                                  │
                            AgentReplyDispatcher
                                  │ sendMessage
                                  ▼
                           [Telegram 回复]

[WebSocket Client] ──RPC──▶ GatewayServer
                                  │
                            RpcDispatcher
                                  ├─ connect
                                  ├─ session.*
                                  ├─ agent.send ──▶ AgentRuntime
                                  └─ skills.list
```
