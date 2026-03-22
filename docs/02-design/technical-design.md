# OpenClaw Java — 技术方案设计

**文档日期：** 2026-03-22
**文档版本：** v1.0
**基于调研：** `docs/01-research/openclaw-architecture-research.md`

---

## 目录

1. [设计目标与约束](#1-设计目标与约束)
2. [整体架构决策](#2-整体架构决策)
3. [技术栈选型](#3-技术栈选型)
4. [包结构设计](#4-包结构设计)
5. [核心模块设计](#5-核心模块设计)
   - 5.1 [Gateway 模块](#51-gateway-模块)
   - 5.2 [Protocol 模块](#52-protocol-模块)
   - 5.3 [Session 模块](#53-session-模块)
   - 5.4 [Agent 模块](#54-agent-模块)
   - 5.5 [Channel 模块](#55-channel-模块)
   - 5.6 [Skill 模块](#56-skill-模块)
   - 5.7 [Memory 模块](#57-memory-模块)
   - 5.8 [Security 模块](#58-security-模块)
   - 5.9 [Config 模块](#59-config-模块)
6. [并发模型](#6-并发模型)
7. [数据持久化设计](#7-数据持久化设计)
8. [LLM Provider 集成](#8-llm-provider-集成)
9. [构建与打包策略](#9-构建与打包策略)
10. [阶段性实现计划](#10-阶段性实现计划)

---

## 1. 设计目标与约束

### 1.1 功能目标（MVP 范围）

| 优先级 | 功能 | 说明 |
|--------|------|------|
| P0 | Gateway WebSocket 服务器 | 监听 18789，实现 RPC 协议 v3 |
| P0 | 协议握手与认证 | challenge-response，token 认证 |
| P0 | Session 生命周期管理 | 创建/激活/压缩/销毁 |
| P0 | Agent 运行时（LLM 调用） | 支持 Anthropic API，流式响应 |
| P1 | Skills 系统 | SKILL.md 加载、懒注入、热重载 |
| P1 | Memory 记忆系统 | JSONL 会话 + MEMORY.md |
| P1 | Telegram Channel | 主力平台，Bot API 接入 |
| P2 | 多 LLM Provider | OpenAI / Google 等扩展 |
| P2 | Docker 沙箱 | exec 工具安全执行 |
| P2 | WebChat Channel | 内置 Web UI |

### 1.2 非功能目标

- **JDK 21**：利用 Virtual Threads（Project Loom）简化并发
- **可运行 fat JAR**：`java -jar openclaw.jar` 零外部依赖启动
- **本地优先**：所有数据默认存储在 `~/.openclaw/`，无需外部数据库
- **协议兼容性**：与原版 OpenClaw 保持 WebSocket 协议 v3 兼容，CLI 客户端可直接对接

### 1.3 不在 MVP 范围

- 21 个 Channel 全量实现（MVP 仅 Telegram + WebChat）
- ClawHub 技能注册表对接
- Docker 沙箱执行
- Canvas / A2UI
- iOS/Android Node

---

## 2. 整体架构决策

### 2.1 架构模式：事件驱动单进程

原版为 Node.js 单进程，Java 版沿用相同理念：

```
┌────────────────────────────────────────────────────────────┐
│                   OpenClaw Java 进程                        │
│                                                             │
│  ┌─────────────┐   ┌──────────────┐   ┌─────────────────┐  │
│  │  Gateway    │   │  Agent       │   │  Channel        │  │
│  │  WS Server  │◄──►  Runtime    │◄──►  Adapters        │  │
│  │  :18789     │   │  (LLM loop)  │   │  (Telegram…)    │  │
│  └──────┬──────┘   └──────┬───────┘   └─────────────────┘  │
│         │                 │                                  │
│  ┌──────▼──────┐   ┌──────▼───────┐   ┌─────────────────┐  │
│  │  Session    │   │  Memory      │   │  Skill          │  │
│  │  Manager   │   │  Engine      │   │  Registry        │  │
│  └──────┬──────┘   └──────────────┘   └─────────────────┘  │
│         │                                                    │
│  ┌──────▼──────┐   ┌──────────────┐                         │
│  │  JSONL      │   │  Config      │                         │
│  │  Storage   │   │  System      │                         │
│  └─────────────┘   └──────────────┘                         │
└────────────────────────────────────────────────────────────┘
```

### 2.2 关键架构决策

| 决策 | 选择 | 理由 |
|------|------|------|
| 并发模型 | JDK 21 Virtual Threads | 阻塞式代码写法，千级并发无压力，与 Node.js 异步等效 |
| 模块间通信 | 同步函数调用 + 内部事件总线 | 简单优先；先同步，热点路径再异步 |
| WebSocket 库 | Java-WebSocket（TooTallNate） | 已在 pom.xml 中，成熟稳定 |
| JSON 序列化 | Jackson（已在 pom.xml） | 标准选择，性能好 |
| HTTP 客户端 | OkHttp（已在 pom.xml） | 用于 LLM API 调用和 Channel REST API |
| 配置格式 | YAML（SnakeYAML，已在 pom.xml） | 比 JSON5 更普及，Java 生态成熟 |
| 本地存储 | 文件系统（JSONL + Markdown） | 与原版一致，无需额外数据库依赖 |
| 向量搜索（Memory P1） | SQLite + sqlite-jdbc | JVM 内嵌，无需独立服务 |

### 2.3 与原版差异点

| 方面 | 原版（TypeScript） | Java 版 |
|------|-------------------|---------|
| 运行时 | Node.js | JVM 21 |
| 并发 | EventLoop + async/await | Virtual Threads |
| Agent 集成 | 嵌入式 Pi Agent 包 | 自研 Agent 循环（直接调用 LLM API） |
| 配置格式 | JSON5 + Zod 验证 | YAML + Bean Validation |
| 技能存储 | `~/.openclaw/skills/` | 相同路径，兼容格式 |
| 协议 | TypeBox Schema 生成 | 手写 POJO + Jackson |

---

## 3. 技术栈选型

### 3.1 依赖清单（最终）

| 分类 | 库 | 版本 | 用途 |
|------|----|------|------|
| WebSocket | java-websocket | 1.5.7 | Gateway WS 服务器 |
| JSON | jackson-databind | 2.18.2 | 协议序列化/反序列化 |
| JSON | jackson-datatype-jsr310 | 2.18.2 | Java 8 时间类型支持 |
| HTTP | okhttp3 | 4.12.0 | LLM API 调用、Channel REST |
| YAML | snakeyaml | 2.3 | 配置文件解析 |
| CLI | picocli | 4.7.6 | 命令行接口 |
| 日志 | slf4j-api + logback | 2.0.16 / 1.5.12 | 结构化日志 |
| 测试 | junit-jupiter | 5.11.4 | 单元/集成测试 |
| 测试 | mockito-core | 5.14.2 | Mock 测试 |
| 验证（新增） | hibernate-validator | 8.0.1 | Bean Validation 配置校验 |
| 模板（新增） | freemarker | 2.3.33 | 系统提示模板渲染 |
| SQLite（P1） | sqlite-jdbc | 3.47.1.0 | Memory 向量搜索存储 |

### 3.2 新增依赖说明

**hibernate-validator**：替代 Zod，对配置 POJO 进行校验，错误信息友好。

**freemarker**：系统提示由 AGENTS.md + SOUL.md + Skills 片段动态组合，使用模板引擎比字符串拼接更可维护。

**sqlite-jdbc**：Memory 模块 P1 阶段引入，JSONL 够用时不引入。

---

## 4. 包结构设计

```
io.openclaw
├── OpenClaw.java                    # 主入口 + CLI（已有）
│
├── config/                          # 配置系统
│   ├── OpenClawConfig.java          # 根配置（已有）
│   ├── GatewayConfig.java           # Gateway 子配置
│   ├── AgentConfig.java             # Agent 子配置（LLM provider、模型等）
│   └── ChannelConfig.java           # Channel 子配置
│
├── gateway/                         # WebSocket Gateway 控制平面
│   ├── GatewayServer.java           # WS 服务器（已有骨架）
│   ├── GatewayMessage.java          # 消息 Record（已有）
│   ├── ClientConnection.java        # 单个 WS 连接状态
│   └── RpcDispatcher.java           # RPC 方法路由分发器
│
├── protocol/                        # 协议层（v3 帧定义）
│   ├── frame/
│   │   ├── RequestFrame.java        # { type:"req", id, method, params }
│   │   ├── ResponseFrame.java       # { type:"res", id, ok, payload/error }
│   │   └── EventFrame.java          # { type:"event", event, payload, seq }
│   ├── rpc/                         # RPC 方法参数/返回值 POJO
│   │   ├── ConnectParams.java
│   │   ├── ConnectResult.java
│   │   ├── SendMessageParams.java
│   │   └── ...（按模块分组）
│   └── ProtocolConstants.java       # PROTOCOL_VERSION = 3, 端口等常量
│
├── session/                         # 会话管理
│   ├── Session.java                 # 会话模型（已有骨架）
│   ├── SessionManager.java          # 会话注册/查找/销毁（已有骨架）
│   ├── SessionKey.java              # Session Key 解析（agent:id:dm:peer 等）
│   └── SessionStore.java            # JSONL 持久化读写
│
├── agent/                           # Agent 运行时
│   ├── AgentRuntime.java            # 核心：上下文组装 → LLM 调用 → 工具执行循环
│   ├── AgentContext.java            # 单次 turn 的上下文（历史、Memory、技能）
│   ├── AgentEvent.java              # Agent 事件（turn_start/tool_call/message 等）
│   ├── AgentEventListener.java      # 事件回调接口
│   ├── ToolExecutor.java            # 工具调用执行器
│   └── BuiltinTools.java            # 内置工具（bash/read/write/search 等）
│
├── llm/                             # LLM Provider 抽象层
│   ├── LlmProvider.java             # 接口：chat(messages) → Stream<Delta>
│   ├── LlmMessage.java              # 消息 POJO（role + content）
│   ├── LlmDelta.java                # 流式增量（文本 delta 或 tool_call）
│   ├── anthropic/
│   │   └── AnthropicProvider.java   # Anthropic Messages API 实现
│   └── openai/
│       └── OpenAiProvider.java      # OpenAI Chat Completions API 实现（P2）
│
├── channel/                         # Channel 适配层
│   ├── Channel.java                 # Channel 接口
│   ├── ChannelMessage.java          # 标准化入站消息
│   ├── ChannelRegistry.java         # Channel 注册表
│   ├── telegram/
│   │   └── TelegramChannel.java     # Telegram Bot API 实现（P1）
│   └── webchat/
│       └── WebChatChannel.java      # 内置 WebChat（P2）
│
├── skill/                           # Skills 系统
│   ├── Skill.java                   # Skill 接口（已有）
│   ├── SkillRegistry.java           # Skill 注册表（已有骨架）
│   ├── SkillMeta.java               # SKILL.md frontmatter 解析结果
│   ├── SkillLoader.java             # 从目录加载 SKILL.md
│   ├── SkillGate.java               # 加载时门控（bins/env/config 检查）
│   └── builtin/
│       └── EchoSkill.java           # 内置示例（已有）
│
├── memory/                          # Memory 记忆系统
│   ├── MemoryEngine.java            # 主入口：查询、写入、flush
│   ├── MemoryStore.java             # JSONL + MEMORY.md 文件操作
│   └── MemorySearchResult.java      # 搜索结果（P1 可先用关键词，P2 加向量）
│
└── security/                        # 安全模型
    ├── AuthManager.java             # Token 认证、设备管理
    ├── DmPolicy.java                # DM 访问策略（pairing/allowlist/open/disabled）
    ├── ToolPolicy.java              # 工具 allow/deny 策略
    └── DeviceStore.java             # 已授权设备持久化
```

---

## 5. 核心模块设计

### 5.1 Gateway 模块

#### 职责

- 启动 WebSocket 服务器，监听 `ws://0.0.0.0:18789`
- 为每个连接维护 `ClientConnection` 状态（角色、已认证、seq 计数器）
- 将收到的 JSON 帧路由到 `RpcDispatcher`
- 向连接推送 Server-Sent 事件

#### 关键类设计

```java
// GatewayServer — WebSocketServer 子类
class GatewayServer extends WebSocketServer {
    void onOpen(WebSocket conn, ClientHandshake handshake);
    void onMessage(WebSocket conn, String message);
    void onClose(WebSocket conn, int code, String reason, boolean remote);
    void onError(WebSocket conn, Exception ex);

    // 推送事件给所有 operator 连接
    void broadcastEvent(EventFrame event);
    // 推送事件给指定连接
    void sendEvent(WebSocket conn, EventFrame event);
}

// ClientConnection — 每个 WS 连接的状态
record ClientConnection(
    WebSocket ws,
    String clientId,          // 客户端声明的 ID
    ClientRole role,          // OPERATOR / NODE / UNKNOWN
    boolean authenticated,
    String deviceId,
    AtomicLong seq,           // 事件序列号
    Instant connectedAt
) {}

// RpcDispatcher — 请求帧分发
class RpcDispatcher {
    ResponseFrame dispatch(ClientConnection conn, RequestFrame req);
    // 注册处理器
    void register(String method, RpcHandler handler);
}

@FunctionalInterface
interface RpcHandler {
    Object handle(ClientConnection conn, JsonNode params) throws RpcException;
}
```

#### 握手流程实现

```
onOpen()  → 生成 nonce → 发送 connect.challenge 事件
onMessage() → 若未认证：期望 method=connect → AuthManager.authenticate()
            → 若已认证：RpcDispatcher.dispatch()
```

---

### 5.2 Protocol 模块

#### 帧序列化策略

使用 Jackson + `@JsonTypeInfo` 实现多态帧反序列化：

```java
// 统一帧（反序列化时通过 "type" 字段区分）
@JsonTypeInfo(use = Id.NAME, property = "type")
@JsonSubTypes({
    @Type(value = RequestFrame.class,  name = "req"),
    @Type(value = ResponseFrame.class, name = "res"),
    @Type(value = EventFrame.class,    name = "event")
})
sealed interface Frame permits RequestFrame, ResponseFrame, EventFrame {}

record RequestFrame(
    @JsonProperty("type") String type,   // "req"
    String id,
    String method,
    JsonNode params
) implements Frame {}

record ResponseFrame(
    @JsonProperty("type") String type,   // "res"
    String id,
    boolean ok,
    @JsonInclude(NON_NULL) JsonNode payload,
    @JsonInclude(NON_NULL) RpcError error
) implements Frame {}

record EventFrame(
    @JsonProperty("type") String type,   // "event"
    String event,
    JsonNode payload,
    long seq,
    @JsonInclude(NON_NULL) String stateVersion
) implements Frame {}
```

#### RPC 方法注册表（MVP 范围）

| 方法名 | 处理器 | 说明 |
|--------|--------|------|
| `connect` | `AuthHandler.connect` | 握手认证 |
| `ping` | `PingHandler.ping` | 心跳保活 |
| `agent.send` | `AgentHandler.send` | 发送消息给 Agent |
| `sessions.list` | `SessionHandler.list` | 列出所有会话 |
| `sessions.get` | `SessionHandler.get` | 获取单个会话 |
| `chat.history` | `ChatHandler.history` | 获取聊天历史 |
| `skills.list` | `SkillHandler.list` | 列出已加载技能 |
| `config.get` | `ConfigHandler.get` | 获取当前配置 |

---

### 5.3 Session 模块

#### Session Key 解析

```java
record SessionKey(
    SessionScope scope,   // MAIN / DM / GROUP / CRON
    String agentId,
    String channelId,     // nullable
    String peerId,        // nullable（DM 场景）
    String groupId        // nullable（群组场景）
) {
    // agent:<agentId>:main
    // agent:<agentId>:<channel>:dm:<peerId>
    // agent:<agentId>:<channel>:group:<groupId>
    static SessionKey parse(String keyStr);
    String toKeyString();
}
```

#### Session 状态机

```
CREATED → ACTIVE → RUNNING（turn 进行中）→ ACTIVE
                ↓（tokens 超限）
           COMPACTING → ACTIVE
                ↓
           EXPIRED（配置时间后清理）
```

#### JSONL 持久化

每行一个 JSON 对象，追加写入，格式如下：

```json
{"type":"message","role":"user","content":"hello","ts":1737264000000}
{"type":"message","role":"assistant","content":"Hi there!","ts":1737264001000,"usage":{"input":10,"output":20}}
{"type":"tool_call","id":"tc_001","name":"bash","input":{"command":"ls"},"ts":1737264002000}
{"type":"tool_result","id":"tc_001","content":"file1.txt\nfile2.txt","ts":1737264003000}
```

---

### 5.4 Agent 模块

#### 核心循环（Agent Turn）

```
输入消息
   ↓
1. 加载 Session 历史（从 JSONL）
2. 查询 Memory（关键词搜索，P2 加向量）
3. 构建系统提示
   = Pi 基础指令 + AGENTS.md + SOUL.md + 技能列表 + Memory 摘要
4. 调用 LLM（流式）
   ↓
5. 逐 delta 处理：
   - 文本 delta → 流式转发给 Channel（PartialReply）
   - tool_call delta → 收集完整工具调用参数
6. 工具调用执行（ToolExecutor）
7. 将工具结果追加为 tool_result 消息
8. 回到步骤 4（继续对话）直到 stop_reason = end_turn
   ↓
9. 持久化 JSONL
10. 投递最终回复到 Channel
```

#### 系统提示构建

```java
class SystemPromptBuilder {
    String build(AgentContext ctx) {
        StringBuilder sb = new StringBuilder();
        // 1. 核心指令
        sb.append(loadBaseInstructions());
        // 2. AGENTS.md（截断至 20,000 字符）
        sb.append(loadAgentsFile(ctx.workspaceDir(), 20_000));
        // 3. SOUL.md（可选）
        sb.append(loadOptionalFile("SOUL.md"));
        // 4. 技能列表（懒加载模式：只列元数据）
        sb.append(skillRegistry.buildPromptFragment());
        // 5. Memory 搜索结果
        sb.append(memoryEngine.search(ctx.lastUserMessage()));
        // 6. 运行时元数据（时间戳等）
        sb.append(buildRuntimeMeta());
        return sb.toString();
    }
}
```

#### 内置工具（MVP）

| 工具名 | 说明 |
|--------|------|
| `read_file` | 读取文件内容 |
| `write_file` | 写入文件内容 |
| `bash` | 执行 shell 命令（ProcessBuilder） |
| `web_search` | 网页搜索（OkHttp → 搜索 API） |
| `send_message` | 通过 Channel 发送消息（跨 Channel 通信） |
| `memory_save` | 向 MEMORY.md 追加记忆 |

---

### 5.5 Channel 模块

#### Channel 接口

```java
interface Channel {
    String channelId();            // e.g., "telegram"
    void start() throws Exception;
    void stop() throws Exception;
    // 发送出站消息（Agent 回复）
    void send(ChannelMessage message) throws Exception;
    // 注册入站消息监听器
    void onMessage(MessageListener listener);
}

record ChannelMessage(
    String channelId,
    String peerId,        // 发送者 ID
    String groupId,       // 群组 ID（nullable）
    String text,
    List<Attachment> attachments,
    Instant timestamp,
    String replyToId      // 回复的消息 ID（nullable）
) {}
```

#### Telegram Channel 设计（P1）

- 使用 OkHttp 轮询 `getUpdates` API（长轮询，timeout=30s）
- Virtual Thread 执行每个 update 处理
- 出站消息调用 `sendMessage` API，超 4096 字符自动分块
- Markdown 转换：将 LLM 输出的 Markdown 转为 Telegram MarkdownV2

```java
class TelegramChannel implements Channel {
    // 长轮询线程（Virtual Thread）
    private void pollLoop();
    // 处理单个 Update
    private void handleUpdate(JsonNode update);
    // 分块发送（按 4096 字符）
    private void sendChunked(String chatId, String text);
}
```

---

### 5.6 Skill 模块

#### SKILL.md 解析

```java
record SkillMeta(
    String name,
    String description,
    String filePath,          // SKILL.md 的绝对路径
    boolean userInvocable,    // 是否暴露为斜杠命令
    boolean disableModelInvocation,
    String commandDispatch,   // "tool" 或 null
    SkillRequires requires    // 门控条件
) {}

record SkillRequires(
    List<String> bins,        // 必须在 PATH 上的二进制
    List<String> env,         // 必须存在的环境变量
    List<String> os           // 平台限制
) {}
```

#### 加载流程

```
扫描目录（workspace/skills → ~/.openclaw/skills → bundled）
    ↓
解析 SKILL.md frontmatter（YAML 部分）
    ↓
门控检查（SkillGate）：bin 存在？env 存在？OS 匹配？
    ↓
通过 → 注册到 SkillRegistry（name → SkillMeta）
失败 → 记录 warn 日志，跳过
```

#### 系统提示片段格式

```
<skills>
  <skill name="image-lab" description="Generate or edit images" location="/path/to/SKILL.md"/>
  <skill name="web-search" description="Search the web" location="/path/to/SKILL.md"/>
</skills>
```

---

### 5.7 Memory 模块

#### 存储布局

```
~/.openclaw/agents/<agentId>/
├── sessions/
│   ├── <sessionKey>.jsonl       # 对话历史
├── memory/
│   ├── MEMORY.md                # 长期精选记忆
│   └── 2026-03-22.md            # 每日追加日志
└── memory.sqlite                # P2：向量索引
```

#### MVP 实现（P1：关键词搜索）

```java
class MemoryEngine {
    // 查询：从 MEMORY.md + 今日/昨日日志中提取相关段落
    List<MemorySearchResult> search(String query, int topK);
    // 写入：向今日日志追加一条记录
    void appendToDaily(String agentId, String content);
    // 触发 flush（压缩前调用）
    void flush(String agentId, AgentRuntime runtime);
}
```

P1 搜索实现：简单字符串包含匹配 + 按行分割；P2 升级为 SQLite + 向量嵌入。

---

### 5.8 Security 模块

#### 认证流程

```java
class AuthManager {
    // 生成 challenge nonce
    String generateChallenge();
    // 验证 connect 请求
    AuthResult authenticate(ConnectParams params, String nonce);
    // 验证 Bearer Token
    boolean verifyToken(String token);
    // 设备授权检查
    boolean isDeviceAuthorized(String deviceId);
}
```

#### DM 策略

```java
enum DmPolicyMode { PAIRING, ALLOWLIST, OPEN, DISABLED }

class DmPolicy {
    // 判断发送者是否允许
    PolicyDecision check(String channelId, String peerId);
    // 生成配对码（6位，1小时有效）
    String generatePairingCode(String channelId, String peerId);
    // 批准配对
    void approvePairing(String channelId, String code);
}
```

---

### 5.9 Config 模块

#### 配置文件路径（优先级从高到低）

1. CLI 参数 `--config`
2. `$OPENCLAW_CONFIG` 环境变量
3. `~/.openclaw/openclaw.yml`
4. 内嵌默认值（`src/main/resources/openclaw.yml`）

#### 配置结构（YAML）

```yaml
gateway:
  host: "127.0.0.1"
  port: 18789
  auth:
    token: ""            # 空=自动生成并写入 ~/.openclaw/token

agents:
  default:
    provider: "anthropic"
    model: "claude-opus-4-6"
    thinkingLevel: "medium"
    historyLimit: 100

skills:
  load:
    watch: true
    watchDebounceMs: 250
  allowBundled: []       # 空=允许全部

channels:
  telegram:
    enabled: false
    botToken: ""
    allowlist: []
    dmPolicy: "pairing"

memory:
  enabled: true
  searchEnabled: true    # P2 时改为向量搜索

llm:
  anthropic:
    apiKey: ""           # 也可从 ANTHROPIC_API_KEY 环境变量读取
  openai:
    apiKey: ""           # P2
```

---

## 6. 并发模型

### 6.1 Virtual Thread 策略

```
WebSocket onMessage 回调        → 提交到 Virtual Thread Executor
每个 Agent Turn（LLM 调用）     → 独立 Virtual Thread（阻塞 OkHttp 调用无压力）
Channel 轮询循环（Telegram）    → 独立 Virtual Thread（长轮询阻塞）
配置文件 Watch                  → 独立 Virtual Thread（WatchService 阻塞）
JSONL 文件写入                  → 顺序写（每个 Session 一把文件锁）
```

### 6.2 Session 并发控制

与原版一致，每个 Session 的 turn 串行执行（防止上下文混乱）：

```java
class Session {
    // 每个 Session 一个单线程 Virtual Thread 执行器
    private final ExecutorService turnExecutor =
        Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());

    Future<TurnResult> submitTurn(TurnInput input) {
        return turnExecutor.submit(() -> runtime.runTurn(input));
    }
}
```

### 6.3 并发数限制（对标原版）

| Lane | 并发数 |
|------|--------|
| 主会话 turn | 4（按原版） |
| Sub-Agent | 8 |
| Cron 任务 | 无限制（Virtual Thread 廉价） |

---

## 7. 数据持久化设计

### 7.1 目录结构

```
~/.openclaw/
├── openclaw.yml              # 用户配置（热重载）
├── token                     # Gateway 认证 Token（自动生成）
├── devices/                  # 已授权设备
│   └── <deviceId>.json
├── agents/
│   └── <agentId>/
│       ├── AGENTS.md         # Agent 人格/指令
│       ├── SOUL.md           # 可选性格文件
│       ├── sessions/
│       │   └── <sessionKey>.jsonl
│       └── memory/
│           ├── MEMORY.md
│           └── 2026-03-22.md
└── skills/                   # 用户安装的技能（兼容原版格式）
    └── <skill-name>/
        └── SKILL.md
```

### 7.2 JSONL Session 格式（完整）

```json
// 每行一条记录，类型通过 "type" 字段区分
{"type":"session_start","sessionKey":"agent:default:main","agentId":"default","ts":1737264000000}
{"type":"message","role":"user","content":"Hello","ts":1737264001000,"channelId":"telegram","peerId":"123456"}
{"type":"message","role":"assistant","content":"Hi!","ts":1737264002000,"usage":{"inputTokens":10,"outputTokens":5,"cacheRead":0,"cacheWrite":0}}
{"type":"tool_call","toolCallId":"tc_001","name":"bash","input":{"command":"date"},"ts":1737264003000}
{"type":"tool_result","toolCallId":"tc_001","content":"Mon Mar 22 2026","isError":false,"ts":1737264004000}
{"type":"compaction","summarizedTurns":50,"ts":1737264100000}
```

---

## 8. LLM Provider 集成

### 8.1 LlmProvider 接口

```java
interface LlmProvider {
    // 流式调用（返回 Java Stream of deltas）
    Stream<LlmDelta> chatStream(LlmRequest request);
    // 非流式调用（等待完整响应）
    LlmResponse chat(LlmRequest request);
    // 获取支持的模型列表
    List<String> availableModels();
}

record LlmRequest(
    String model,
    List<LlmMessage> messages,
    String systemPrompt,
    List<ToolDefinition> tools,
    int maxTokens,
    ThinkingConfig thinking     // nullable
) {}

sealed interface LlmDelta permits TextDelta, ToolCallDelta, StopDelta {}
record TextDelta(String text) implements LlmDelta {}
record ToolCallDelta(String id, String name, String inputJson, boolean complete) implements LlmDelta {}
record StopDelta(StopReason reason, Usage usage) implements LlmDelta {}
```

### 8.2 Anthropic Provider 实现要点

- 使用 OkHttp 调用 `https://api.anthropic.com/v1/messages`
- 设置 `"stream": true`，解析 SSE（Server-Sent Events）
- SSE 事件类型映射：
  - `content_block_delta` (type=text_delta) → `TextDelta`
  - `content_block_delta` (type=input_json_delta) → `ToolCallDelta`
  - `message_stop` → `StopDelta`
- 支持 `anthropic-beta: interleaved-thinking-2025-05-14` 头（思维链）
- 失败重试：429（rate limit）退避重试，最多 3 次

---

## 9. 构建与打包策略

### 9.1 可执行 Fat JAR

已在 `pom.xml` 中配置 `maven-shade-plugin`，执行：

```bash
mvn package -DskipTests
java -jar target/openclaw-java-0.1.0-SNAPSHOT.jar start
```

### 9.2 开发时快速启动

```bash
mvn compile exec:java -Dexec.mainClass=io.openclaw.OpenClaw -Dexec.args="start --config openclaw.yml"
```

### 9.3 模块化构建（未来）

当前为单模块 Maven 项目，待代码量增大后可拆分：

```
openclaw-java/
├── openclaw-core/          # Gateway、Protocol、Session、Agent
├── openclaw-channels/      # Channel 适配器
├── openclaw-skills/        # Skills 系统
└── openclaw-cli/           # CLI 入口
```

---

## 10. 阶段性实现计划

按复杂度和依赖关系分 4 个子阶段：

### 子阶段 A：Gateway 骨架 + 协议握手

**产出**：可以用 WebSocket 客户端连接并完成握手
- Protocol 帧 POJO（RequestFrame/ResponseFrame/EventFrame）
- GatewayServer 实现（onOpen/onMessage/onClose）
- AuthManager（challenge-nonce + token 验证）
- RpcDispatcher（connect/ping/sessions.list 方法）

### 子阶段 B：Session + Agent + LLM

**产出**：发送消息，Agent 调用 LLM 流式回复，持久化 JSONL
- SessionKey 解析、SessionManager、SessionStore（JSONL 读写）
- AgentRuntime（turn 循环：上下文 → LLM → 响应）
- AnthropicProvider（SSE 流式调用）
- SystemPromptBuilder

### 子阶段 C：Skills + Memory + Telegram

**产出**：Telegram 可用，技能可加载，Memory 可读写
- SkillLoader + SkillGate + SkillMeta 解析
- MemoryEngine（关键词搜索，JSONL + MEMORY.md）
- TelegramChannel（长轮询 + 消息分块）
- DmPolicy（pairing 模式）

### 子阶段 D：完善 + 测试

**产出**：单元测试覆盖核心路径，CI 通过
- 完善错误处理和日志
- 单元测试（Protocol 序列化、SessionKey 解析、SkillGate）
- 集成测试（GatewayServer 握手流程）
- 整理文档和配置示例

---

*文档结束。下一步：阶段三（需求拆解），将上述设计拆解为可跟踪的功能需求列表。*
