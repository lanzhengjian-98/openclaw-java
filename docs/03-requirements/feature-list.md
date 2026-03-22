# OpenClaw Java — Feature List

**文档日期：** 2026-03-22
**文档版本：** v1.0
**基于技术方案：** `docs/02-design/technical-design.md`

---

## 文档说明

### 层级约定

```
Feature（F）   — 完整可独立测试的功能单元，允许声明依赖
  └─ Sub-Feature（F.x）  — 可选，最多 2 层深
       └─ Task（T）       — 开发任务，代码改动 ≤ 500 行
```

### 标记说明

| 标记 | 含义 |
|------|------|
| `[P0]` | MVP 必须实现 |
| `[P1]` | 第二优先级 |
| `[P2]` | 后续扩展 |
| `depends: Fxx` | 本 Feature 依赖的前置 Feature |
| `~nnn行` | 预估代码改动行数（新增+修改） |

---

## Feature 总览

| ID | 名称 | 优先级 | 依赖 |
|----|------|--------|------|
| F01 | 配置系统 | P0 | — |
| F02 | 协议帧（Protocol Frames） | P0 | — |
| F03 | Gateway WebSocket 服务器 | P0 | F02 |
| F04 | 握手与认证 | P0 | F02, F03 |
| F05 | Session 管理 | P0 | F04 |
| F06 | JSONL 会话持久化 | P0 | F05 |
| F07 | LLM Provider 抽象层 | P0 | — |
| F08 | Anthropic Provider | P0 | F07 |
| F09 | 系统提示构建器 | P0 | F06, F07 |
| F10 | Agent Turn 循环 | P0 | F08, F09 |
| F11 | 工具执行框架 | P1 | F10 |
| F12 | Skills 系统 | P1 | F09 |
| F13 | Memory 记忆系统（MVP） | P1 | F06 |
| F14 | Telegram Channel | P1 | F10, F13 |
| F15 | 端到端消息路由 | P1 | F14 |

---

## F01 配置系统 `[P0]`

**描述：** 从 YAML 文件加载全局配置，支持默认值合并与环境变量覆盖。

**可测试性：** 从文件/classpath 加载配置，断言各字段值正确，验证默认值填充逻辑。

**depends：** 无

---

### T01.1 — 配置 POJO 定义 `~200行`

**涉及文件（新建）：**
- `config/GatewayConfig.java` — host, port, auth(token)
- `config/AgentConfig.java` — provider, model, thinkingLevel, historyLimit, maxTokens
- `config/LlmConfig.java` — anthropic(apiKey), openai(apiKey)
- `config/ChannelConfig.java` — telegram(enabled, botToken, allowlist, dmPolicy)
- `config/SkillsConfig.java` — load(watch, watchDebounceMs), allowBundled

**内容：** 纯 POJO，含 getter/setter 与合理默认值（通过字段初始值设定）。无逻辑。

---

### T01.2 — OpenClawConfig 完善 `~250行`

**涉及文件（修改）：**
- `config/OpenClawConfig.java` — 完善 load() 方法

**内容：**
1. 优先级链：CLI 参数路径 → `$OPENCLAW_CONFIG` 环境变量 → `~/.openclaw/openclaw.yml` → classpath 内嵌默认值
2. SnakeYAML 解析 + 手动 merge（默认值不被 null 覆盖）
3. 环境变量覆盖（`ANTHROPIC_API_KEY` → `llm.anthropic.apiKey`）

---

### T01.3 — 配置系统单元测试 `~150行`

**涉及文件（新建）：**
- `test/.../config/OpenClawConfigTest.java`

**测试场景：**
- 从 classpath 加载默认配置，验证 gateway.port == 18789
- 从临时文件加载，验证字段覆盖
- 环境变量覆盖 apiKey
- 缺失可选字段时默认值正确

---

## F02 协议帧 `[P0]`

**描述：** 定义 WebSocket 协议 v3 的三种帧类型（请求/响应/事件）及 JSON 序列化。

**可测试性：** 对每种帧进行序列化后反序列化，断言往返一致；测试错误响应帧格式。

**depends：** 无

---

### T02.1 — 帧 POJO 定义 `~250行`

**涉及文件（新建）：**
- `protocol/frame/Frame.java` — sealed interface
- `protocol/frame/RequestFrame.java` — type, id, method, params(JsonNode)
- `protocol/frame/ResponseFrame.java` — type, id, ok, payload(JsonNode), error(RpcError)
- `protocol/frame/EventFrame.java` — type, event, payload(JsonNode), seq, stateVersion
- `protocol/frame/RpcError.java` — code, message, details(JsonNode)
- `protocol/ProtocolConstants.java` — PROTOCOL_VERSION=3, DEFAULT_PORT=18789

**注意：** `params`/`payload` 统一使用 `JsonNode` 保持灵活性，具体结构由上层 handler 解析。

---

### T02.2 — FrameCodec 序列化工具 `~200行`

**涉及文件（新建）：**
- `protocol/FrameCodec.java`

**内容：**
1. 配置 Jackson `ObjectMapper`：注册 JavaTimeModule，关闭 `FAIL_ON_UNKNOWN_PROPERTIES`
2. `Frame decode(String json)` — 通过 `type` 字段多态反序列化
3. `String encode(Frame frame)` — 序列化为 JSON 字符串
4. `ResponseFrame ok(String id, Object payload)` — 构建成功响应的静态工厂
5. `ResponseFrame err(String id, String code, String msg)` — 构建错误响应的静态工厂
6. `EventFrame event(String name, Object payload, long seq)` — 构建事件帧的静态工厂

---

### T02.3 — 协议帧单元测试 `~150行`

**涉及文件（新建）：**
- `test/.../protocol/FrameCodecTest.java`

**测试场景：**
- 序列化/反序列化各帧类型往返一致
- `type` 字段正确区分帧类型
- 错误响应帧包含正确 error 结构
- 含 `null` 可选字段时不序列化（`@JsonInclude(NON_NULL)`）
- 未知 `type` 抛出可识别异常

---

## F03 Gateway WebSocket 服务器 `[P0]`

**描述：** 启动 WebSocket 服务器，维护连接生命周期，每个连接持有状态对象。

**可测试性：** 启动服务器，用 WebSocket 客户端连接，验证连接建立/断开事件触发；验证非 JSON 消息触发连接关闭。

**depends：** F02

---

### T03.1 — ClientConnection 定义 `~150行`

**涉及文件（新建）：**
- `gateway/ClientConnection.java`

**内容：**
```
字段：WebSocket ws, String clientId, ClientRole role(OPERATOR/NODE/UNKNOWN),
      boolean authenticated, String deviceId, AtomicLong seq, Instant connectedAt
方法：nextSeq(), isOperator(), send(Frame)（内部调用 FrameCodec.encode）
```

---

### T03.2 — GatewayServer 完善 `~300行`

**涉及文件（修改）：**
- `gateway/GatewayServer.java`

**内容：**
1. `onOpen` — 创建 `ClientConnection`，注册到 `ConcurrentHashMap<WebSocket, ClientConnection>`，推送 `connect.challenge` 事件
2. `onClose` — 移除连接，记录日志
3. `onError` — 记录错误，不主动关闭（由 onClose 处理）
4. `onMessage` — 解析帧（`FrameCodec.decode`），分发到 `RpcDispatcher`，捕获异常发送错误响应
5. `broadcastEvent(EventFrame)` — 广播给所有已认证 operator 连接
6. `sendEvent(WebSocket, EventFrame)` — 推送给指定连接

---

### T03.3 — Gateway 基础集成测试 `~200行`

**涉及文件（新建）：**
- `test/.../gateway/GatewayServerTest.java`

**测试场景：**
- 服务器启动后可连接（随机端口）
- 连接后收到 `connect.challenge` 事件
- 发送非 JSON 消息后连接关闭
- 发送合法帧但方法不存在时收到错误响应
- 服务器停止后连接断开

---

## F04 握手与认证 `[P0]`

**描述：** 实现 WebSocket 协议 v3 握手流程：challenge-response 认证，版本协商，发放设备令牌。

**可测试性：** 用合法 token 完成握手收到 `hello-ok`；用非法 token 收到错误响应；版本不兼容时连接关闭。

**depends：** F02, F03

---

### T04.1 — AuthManager `~250行`

**涉及文件（新建）：**
- `security/AuthManager.java`

**内容：**
1. `generateNonce()` — 生成 32 字节随机 nonce，base64 编码
2. `generateToken()` — 首次启动自动生成并写入 `~/.openclaw/token`
3. `verifyToken(String token)` — 常量时间比较（防时序攻击）
4. `issueDeviceToken(String deviceId)` — 生成设备令牌（UUID + HMAC-SHA256）
5. `verifyDeviceToken(String deviceId, String token)` — 验证
6. `DeviceStore` 依赖注入（持久化已授权设备到 `~/.openclaw/devices/`）

---

### T04.2 — Connect RPC Handler `~200行`

**涉及文件（新建）：**
- `protocol/rpc/connect/ConnectParams.java` — 含 client, role, scopes, auth, device, minProtocol, maxProtocol
- `protocol/rpc/connect/ConnectResult.java` — 含 type("hello-ok"), protocol, policy, auth
- `gateway/handlers/ConnectHandler.java` — implements RpcHandler

**内容：** 验证 token → 版本协商 → 发放设备令牌 → 更新 ClientConnection → 返回 hello-ok

---

### T04.3 — RpcDispatcher `~200行`

**涉及文件（新建）：**
- `gateway/RpcDispatcher.java`

**内容：**
1. `register(String method, RpcHandler handler)` — 方法注册
2. `dispatch(ClientConnection conn, RequestFrame req) → ResponseFrame` — 分发调用
3. 认证检查：未认证连接只允许 `connect` 方法，其他方法返回 `UNAUTHORIZED` 错误
4. 幂等性缓存：维护 `LinkedHashMap<String, ResponseFrame>`（按 id 缓存最近 1000 个响应，LRU）
5. 异常统一捕获转换为错误响应

---

### T04.4 — 握手流程集成测试 `~200行`

**涉及文件（新建）：**
- `test/.../gateway/HandshakeTest.java`

**测试场景：**
- 合法 token 完成握手，收到 hello-ok，role 与 scopes 正确
- 非法 token 收到 `UNAUTHORIZED` 错误
- `minProtocol > 3` 收到版本不兼容错误
- 已认证后重复发送 connect 请求收到错误
- 未认证连接发送非 connect 方法收到 `UNAUTHORIZED`

---

## F05 Session 管理 `[P0]`

**描述：** Session 的创建、查找、状态流转与 RPC 接口。

**可测试性：** 通过 RPC 创建、列出、获取 Session；验证 Session Key 各格式解析正确。

**depends：** F04

---

### F05.1 Session Key 解析

**描述：** 将字符串形式的 Session Key 解析为结构化对象，支持 5 种格式。

**可测试性：** 对 5 种 Key 格式进行解析和往返序列化断言。

#### T05.1.1 — SessionKey 实现 `~200行`

**涉及文件（新建）：**
- `session/SessionKey.java`

**内容：**
```
5 种格式：
  agent:<agentId>:main
  agent:<agentId>:<channel>:dm:<peerId>
  agent:<agentId>:<channel>:group:<groupId>
  agent:<agentId>:<channel>:channel:<channelId>
  cron:<jobId>

方法：parse(String) → SessionKey（工厂方法）
      toKeyString() → String（往返序列化）
      scope() → SessionScope 枚举（MAIN/DM/GROUP/CHANNEL/CRON）
```

#### T05.1.2 — SessionKey 单元测试 `~150行`

**涉及文件（新建）：**
- `test/.../session/SessionKeyTest.java`

**测试场景：** 5 种格式各自解析+往返、非法格式抛异常、null/空串处理

---

### F05.2 Session 生命周期

**描述：** Session 状态机与管理器，支持并发安全的 CRUD 操作。

**可测试性：** 创建 Session，流转状态，验证并发安全（多线程同时访问同一 Session）。

#### T05.2.1 — Session 状态机 `~200行`

**涉及文件（修改/重写）：**
- `session/Session.java`

**内容：**
```
状态枚举：CREATED → ACTIVE ↔ RUNNING → COMPACTING → ACTIVE → EXPIRED
字段：SessionKey key, SessionState state, String agentId,
      Instant createdAt, Instant lastActiveAt, AtomicInteger turnCount
方法：transitionTo(SessionState)（校验合法转换），submitTurn(Callable)（单线程 Virtual Thread Executor）
```

#### T05.2.2 — SessionManager 完善 `~250行`

**涉及文件（修改/重写）：**
- `session/SessionManager.java`

**内容：**
1. `getOrCreate(SessionKey)` — 线程安全创建
2. `get(SessionKey)` — 查找，不存在返回 Optional.empty()
3. `list(String agentId)` — 列出指定 Agent 的所有 Session
4. `destroy(SessionKey)` — 销毁并清理资源
5. 过期清理定时任务（Virtual Thread，每 5 分钟扫描）

#### T05.2.3 — Session RPC Handlers `~200行`

**涉及文件（新建）：**
- `gateway/handlers/SessionHandler.java`

**注册方法：** `sessions.list`、`sessions.get`、`sessions.create`、`sessions.delete`

#### T05.2.4 — Session 管理单元测试 `~200行`

**涉及文件（新建）：**
- `test/.../session/SessionManagerTest.java`

**测试场景：** 并发 getOrCreate 不重复创建、状态流转合法性校验、destroy 清理资源

---

## F06 JSONL 会话持久化 `[P0]`

**描述：** 将对话事件（消息、工具调用、工具结果）以 JSONL 格式追加写入磁盘，并支持读回。

**可测试性：** 写入多条记录，读回断言内容与顺序一致；验证多线程并发写入不乱序（同一 Session 串行）。

**depends：** F05

---

### T06.1 — SessionRecord 类型层次 `~250行`

**涉及文件（新建）：**
- `session/record/SessionRecord.java` — sealed interface，type 字段区分
- `session/record/SessionStartRecord.java` — sessionKey, agentId, ts
- `session/record/MessageRecord.java` — role, content, ts, channelId, peerId, usage(inputTokens, outputTokens)
- `session/record/ToolCallRecord.java` — toolCallId, name, inputJson, ts
- `session/record/ToolResultRecord.java` — toolCallId, content, isError, ts
- `session/record/CompactionRecord.java` — summarizedTurns, ts

---

### T06.2 — SessionStore `~250行`

**涉及文件（新建）：**
- `session/SessionStore.java`

**内容：**
1. 根目录：`~/.openclaw/agents/<agentId>/sessions/`
2. `append(SessionKey, SessionRecord)` — 追加一行 JSON，使用 `FileLock` 保证进程级安全
3. `readAll(SessionKey) → List<SessionRecord>` — 逐行解析，跳过解析失败的行（记录 warn）
4. `readLast(SessionKey, int n) → List<SessionRecord>` — 从末尾读取 n 条消息（用于限制上下文）
5. `delete(SessionKey)` — 删除文件

---

### T06.3 — JSONL 持久化单元测试 `~200行`

**涉及文件（新建）：**
- `test/.../session/SessionStoreTest.java`

**测试场景（使用临时目录）：**
- 写入各类型 Record，读回类型和字段正确
- readLast(key, 5) 返回最后 5 条
- 并发 append 不乱序（同 Session 使用同一 Executor）
- 文件损坏（含非法 JSON 行）时跳过并继续

---

## F07 LLM Provider 抽象层 `[P0]`

**描述：** 定义与具体 LLM 无关的接口和数据模型，为 Agent 提供统一调用入口。

**可测试性：** MockLlmProvider 实现接口，返回预设响应序列；验证接口契约（流式、非流式、工具调用 delta）。

**depends：** 无

---

### T07.1 — LLM 模型 POJO `~250行`

**涉及文件（新建）：**
- `llm/LlmMessage.java` — role(USER/ASSISTANT/TOOL_RESULT), content, toolCallId
- `llm/LlmDelta.java` — sealed interface，子类：TextDelta, ToolCallDelta, StopDelta
- `llm/ToolDefinition.java` — name, description, inputSchema(JsonNode)
- `llm/ToolCall.java` — id, name, inputJson（完整工具调用，由 delta 组装）
- `llm/LlmRequest.java` — model, messages, systemPrompt, tools, maxTokens, thinkingLevel
- `llm/LlmResponse.java` — content, toolCalls, stopReason, usage
- `llm/Usage.java` — inputTokens, outputTokens, cacheReadTokens, cacheWriteTokens
- `llm/StopReason.java` — END_TURN, TOOL_USE, MAX_TOKENS, ERROR 枚举

---

### T07.2 — LlmProvider 接口 `~100行`

**涉及文件（新建）：**
- `llm/LlmProvider.java`

**内容：**
```java
interface LlmProvider {
    String providerId();                          // "anthropic" / "openai"
    Stream<LlmDelta> chatStream(LlmRequest req);  // 流式调用
    LlmResponse chat(LlmRequest req);             // 非流式（内部收集流）
    List<String> availableModels();
}
```

---

### T07.3 — MockLlmProvider + 接口测试 `~150行`

**涉及文件（新建）：**
- `test/.../llm/MockLlmProvider.java` — 接受预设 delta 列表，按顺序返回
- `test/.../llm/LlmProviderContractTest.java`

**测试场景：**
- 流式 TextDelta 序列正确返回
- ToolCallDelta 组装成完整 ToolCall（多个 inputJson 片段拼接）
- StopDelta 的 stopReason 和 usage 正确

---

## F08 Anthropic Provider `[P0]`

**描述：** 实现调用 Anthropic Messages API 的 LlmProvider，支持 SSE 流式响应、工具调用、思维链。

**可测试性（单元）：** 用 OkHttp MockWebServer 模拟 API，验证请求构建和响应解析。
**可测试性（集成）：** 标注 `@EnabledIfEnvironmentVariable(named="ANTHROPIC_API_KEY")`，实测真实 API。

**depends：** F07

---

### T08.1 — Anthropic 请求构建 `~300行`

**涉及文件（新建）：**
- `llm/anthropic/AnthropicRequestBuilder.java`

**内容：**
1. `LlmRequest` → Anthropic JSON body（`model`, `messages`, `system`, `tools`, `stream`, `max_tokens`）
2. 消息格式转换（`TOOL_RESULT` role → `user` + `tool_result` content block）
3. 工具定义转换（`ToolDefinition` → Anthropic `tools` 数组格式）
4. 思维链参数（`thinkingLevel` → `thinking` 配置，附加 beta header）
5. 请求头构建（`x-api-key`, `anthropic-version`, `content-type`）

---

### T08.2 — SSE 流解析器 `~250行`

**涉及文件（新建）：**
- `llm/anthropic/AnthropicSseParser.java`

**内容：**
SSE 行格式：`event: <type>\ndata: <json>\n\n`，解析为 `LlmDelta` 流

| SSE 事件 | 映射 |
|----------|------|
| `content_block_delta` (text_delta) | `TextDelta` |
| `content_block_delta` (input_json_delta) | `ToolCallDelta(complete=false)` |
| `content_block_stop` + 当前块为 tool_use | `ToolCallDelta(complete=true)` |
| `message_delta` (stop_reason) | `StopDelta` |
| `thinking` block delta | 忽略（或记录 trace 日志） |

---

### T08.3 — AnthropicProvider 主类 + 重试 `~250行`

**涉及文件（新建）：**
- `llm/anthropic/AnthropicProvider.java`

**内容：**
1. OkHttp 客户端配置（超时、连接池）
2. `chatStream()` — 发请求，调用 `AnthropicSseParser`，返回 `Stream<LlmDelta>`
3. `chat()` — 收集流，返回 `LlmResponse`
4. 重试逻辑：HTTP 429 指数退避（1s → 2s → 4s），最多 3 次；其他 4xx 直接抛异常

---

### T08.4 — Anthropic Provider 测试 `~250行`

**涉及文件（新建）：**
- `test/.../llm/anthropic/AnthropicSseParserTest.java` — 单元：解析各 SSE 事件类型 `~150行`
- `test/.../llm/anthropic/AnthropicProviderIntegrationTest.java` — 集成：`@EnabledIfEnvironmentVariable` `~100行`

---

## F09 系统提示构建器 `[P0]`

**描述：** 将多个来源（AGENTS.md、SOUL.md、Skills 元数据、Memory 摘要、运行时元数据）组合成 LLM 系统提示。

**可测试性：** 构造包含各部分的 AgentContext，生成系统提示，断言各部分内容存在且顺序正确；验证 AGENTS.md 截断逻辑。

**depends：** F06, F07

---

### T09.1 — AgentContext `~200行`

**涉及文件（新建）：**
- `agent/AgentContext.java`

**内容：**
```
字段：Session session, String agentId, Path workspaceDir,
      List<LlmMessage> history,          // 从 JSONL 加载
      List<MemorySnippet> memoryResults, // 从 MemoryEngine 查询
      List<SkillMeta> skills,            // 当前可用技能列表
      String lastUserMessage,            // 触发本次 turn 的用户消息
      Map<String,String> runtimeMeta    // 时间戳等
```

---

### T09.2 — SystemPromptBuilder `~300行`

**涉及文件（新建）：**
- `agent/SystemPromptBuilder.java`

**内容（按顺序组装）：**
1. 基础 Agent 指令（硬编码，工具调用语法、安全护栏）
2. `AGENTS.md` 内容（截断至 20,000 字符，超出记录 warn）
3. `SOUL.md` 内容（可选，文件不存在时跳过）
4. Skills 片段（`<skills>...</skills>` XML 格式，懒加载模式）
5. Memory 摘要（`<memory>...</memory>` 格式）
6. 运行时元数据（当前时间、agentId、工作目录等）

---

### T09.3 — SystemPromptBuilder 单元测试 `~200行`

**涉及文件（新建）：**
- `test/.../agent/SystemPromptBuilderTest.java`

**测试场景（使用临时目录）：**
- AGENTS.md 内容正确注入
- SOUL.md 不存在时不报错
- AGENTS.md 超 20,000 字符时截断
- Skills 片段格式正确（含 name/description/location）
- Memory 摘要注入
- 各部分顺序符合预期

---

## F10 Agent Turn 循环 `[P0]`

**描述：** 完整的一次 Agent 对话轮次：加载上下文 → 构建提示 → LLM 流式调用 → 收集响应 → 持久化 → 投递回复。

**可测试性：** 用 MockLlmProvider 注入预设响应，发送消息触发 turn，断言 JSONL 写入正确，回复内容符合预期。

**depends：** F08（或 MockLlmProvider），F09

---

### T10.1 — AgentEvent 系统 `~200行`

**涉及文件（新建）：**
- `agent/event/AgentEvent.java` — sealed interface
- `agent/event/TurnStartEvent.java` — sessionKey, turnIndex
- `agent/event/TextDeltaEvent.java` — delta(String)
- `agent/event/ToolCallStartEvent.java` — toolCallId, toolName
- `agent/event/ToolResultEvent.java` — toolCallId, isError
- `agent/event/TurnEndEvent.java` — sessionKey, usage, stopReason
- `agent/event/AgentEventListener.java` — `void onEvent(AgentEvent event)`

---

### T10.2 — AgentRuntime 核心 `~400行`

**涉及文件（新建）：**
- `agent/AgentRuntime.java`

**内容（Turn 循环主体）：**
```
runTurn(TurnInput input):
  1. 从 SessionStore 加载历史（readLast N 条）
  2. 从 MemoryEngine 搜索相关记忆（P1 前返回空）
  3. 构建 AgentContext
  4. SystemPromptBuilder.build(context)
  5. 组装 LlmRequest（历史消息 + 系统提示）
  6. LlmProvider.chatStream() → 逐 delta 处理：
     a. TextDelta → 触发 TextDeltaEvent，缓冲文本
     b. ToolCallDelta(complete=true) → 触发 ToolCallStartEvent，加入待执行队列
     c. StopDelta(TOOL_USE) → 执行所有待执行工具（串行），构建 tool_result 消息
     d. StopDelta(END_TURN) → 结束循环
  7. 如有工具调用 → 将结果追加到消息列表 → 回到步骤 5（继续对话）
  8. SessionStore.append 所有新记录
  9. 触发 TurnEndEvent
```

**说明：** 工具执行在 P1（F11）前用 stub 实现（直接返回 "tool not implemented"）。

---

### T10.3 — agent.send RPC Handler `~250行`

**涉及文件（新建）：**
- `gateway/handlers/AgentHandler.java`

**内容：**
1. `agent.send` 方法：接收 `{sessionKey, message, channelId, peerId}`
2. 解析 SessionKey，`SessionManager.getOrCreate`
3. `session.submitTurn(...)` 提交 turn
4. 在 turn 执行过程中，将 `AgentEvent` 转换为 `EventFrame` 推送给发起连接
5. turn 完成后发送 `TurnEndEvent` 对应的响应帧

---

### T10.4 — Agent Turn 集成测试 `~250行`

**涉及文件（新建）：**
- `test/.../agent/AgentRuntimeTest.java`

**测试场景（MockLlmProvider）：**
- 纯文本回复：发送消息，收到 TextDelta 序列，JSONL 写入 user+assistant 两条 MessageRecord
- 工具调用 stub：LLM 返回 tool_use → 工具返回 "not implemented" → LLM 继续对话
- 历史上下文：第二轮发送时，第一轮历史正确加载并传递给 LLM
- Session 状态：turn 期间为 RUNNING，结束后回到 ACTIVE

---

## F11 工具执行框架 `[P1]`

**描述：** 工具的注册、策略过滤和执行，包含核心内置工具（read_file/write_file/bash/memory_save）。

**可测试性：** 注册工具，触发 LLM 工具调用，验证工具正确执行；验证 deny 策略阻止执行。

**depends：** F10

---

### F11.1 工具注册与策略

**描述：** 工具定义注册表与 allow/deny 策略引擎。

**可测试性：** 注册工具，验证 allow/deny 策略正确过滤，被 deny 的工具返回策略拒绝错误。

#### T11.1.1 — ToolRegistry `~200行`

**涉及文件（新建）：**
- `agent/tool/ToolExecutor.java` — `interface ToolExecutor { String name(); ToolDefinition definition(); String execute(JsonNode input); }`
- `agent/tool/ToolRegistry.java` — `register(ToolExecutor)`, `get(String name)`, `listDefinitions()`

#### T11.1.2 — ToolPolicy `~200行`

**涉及文件（新建）：**
- `agent/tool/ToolPolicy.java`

**内容：**
```
配置：allow(List<String>), deny(List<String>)（支持 * 通配）
方法：isAllowed(String toolName) → boolean
优先级：deny 高于 allow；未配置时默认 allow
从 AgentConfig.tools 加载
```

#### T11.1.3 — 工具框架单元测试 `~150行`

**涉及文件（新建）：**
- `test/.../agent/tool/ToolPolicyTest.java`

**测试场景：** allow+deny 组合策略、通配符、默认 allow

---

### F11.2 内置工具实现

**描述：** 实现核心内置工具，集成到 AgentRuntime 的工具执行流程。

**可测试性：** 直接调用每个工具的 `execute()` 方法，验证输入/输出和错误处理。

#### T11.2.1 — read_file 工具 `~150行`

**涉及文件（新建）：**
- `agent/tool/builtin/ReadFileTool.java`

**内容：** 读取指定路径文件内容，路径必须在 workspaceDir 内（防路径穿越），超 50KB 时截断并提示。

#### T11.2.2 — write_file 工具 `~150行`

**涉及文件（新建）：**
- `agent/tool/builtin/WriteFileTool.java`

**内容：** 写入指定路径，路径安全检查同 read_file，自动创建父目录，返回写入字节数。

#### T11.2.3 — bash 工具 `~250行`

**涉及文件（新建）：**
- `agent/tool/builtin/BashTool.java`

**内容：**
1. `ProcessBuilder` 执行命令，`inheritIO = false`，设置 workingDir
2. stdout + stderr 合并捕获（最多 10KB，超出截断）
3. 超时控制（默认 30s，可配置），超时时 destroy 进程
4. 返回格式：`{"stdout":"...","exit_code":0}`

#### T11.2.4 — memory_save 工具 `~100行`

**涉及文件（新建）：**
- `agent/tool/builtin/MemorySaveTool.java`

**内容：** 接收 `{"content": "..."}` 参数，调用 `MemoryEngine.appendToDaily()`，返回确认消息。

#### T11.2.5 — 内置工具单元测试 `~250行`

**涉及文件（新建）：**
- `test/.../agent/tool/builtin/ReadFileToolTest.java` `~80行`
- `test/.../agent/tool/builtin/WriteFileToolTest.java` `~80行`
- `test/.../agent/tool/builtin/BashToolTest.java` `~90行`

**测试场景：** 路径穿越被拒绝、超大文件截断、bash 超时处理、退出码非 0 时内容仍返回

---

## F12 Skills 系统 `[P1]`

**描述：** 从目录加载 SKILL.md 文件，解析元数据，通过门控过滤，注册到注册表，动态生成系统提示片段。

**可测试性：** 在临时目录放置 SKILL.md，调用加载，验证注册表内容；验证门控过滤（缺少 env/bin 时跳过）。

**depends：** F09

---

### F12.1 SKILL.md 解析

**描述：** 解析 SKILL.md 的 YAML frontmatter，转换为 SkillMeta 对象。

**可测试性：** 给定各种 SKILL.md 内容，验证解析结果字段正确；验证缺失必填字段时的错误处理。

#### T12.1.1 — SkillMeta + SkillParser `~250行`

**涉及文件（新建）：**
- `skill/SkillMeta.java` — name, description, filePath, userInvocable, disableModelInvocation, commandDispatch, requires(SkillRequires)
- `skill/SkillRequires.java` — bins, anyBins, env, os, config, always
- `skill/SkillParser.java` — `SkillMeta parse(Path skillMdPath)`（读取文件，分离 frontmatter 与 body，SnakeYAML 解析）

#### T12.1.2 — SkillParser 单元测试 `~150行`

**涉及文件（新建）：**
- `test/.../skill/SkillParserTest.java`

**测试场景：** 完整 frontmatter、最小字段、userInvocable 默认值 true、非法 YAML 不崩溃

---

### F12.2 技能加载与门控

**描述：** 扫描目录，过滤门控条件，注册有效技能，生成系统提示片段。

**可测试性：** 构造包含通过/失败门控条件的技能目录，验证加载结果；验证系统提示片段 XML 格式正确。

#### T12.2.1 — SkillGate `~200行`

**涉及文件（新建）：**
- `skill/SkillGate.java`

**内容：**
1. `boolean passes(SkillRequires req)` — 检查 bins（`which` 命令）、env（`System.getenv`）、os（`os.name`）
2. `always=true` 时跳过所有检查
3. 失败时记录具体原因（缺少哪个 bin/env）

#### T12.2.2 — SkillLoader `~250行`

**涉及文件（新建）：**
- `skill/SkillLoader.java`

**内容：**
1. 扫描顺序：`workspaceDir/skills` → `~/.openclaw/skills` → classpath bundled skills
2. 递归查找 `SKILL.md` 文件（每个子目录一个技能）
3. 调用 `SkillParser.parse()` + `SkillGate.passes()`
4. 结果注册到 `SkillRegistry`

#### T12.2.3 — SkillRegistry 完善 + 提示片段 `~200行`

**涉及文件（修改/重写）：**
- `skill/SkillRegistry.java`

**内容：**
1. `register(SkillMeta)` — 名称去重（workspace > user > bundled 优先级）
2. `get(String name) → Optional<SkillMeta>`
3. `listAll() → List<SkillMeta>`
4. `buildPromptFragment() → String` — 生成 `<skills>...</skills>` XML 片段
5. `getSkillCount() → int`

#### T12.2.4 — skills.list RPC Handler `~100行`

**涉及文件（修改）：**
- `gateway/handlers/SkillHandler.java`

**注册方法：** `skills.list` — 返回 `[{name, description, userInvocable}]` 列表

#### T12.2.5 — Skills 系统单元测试 `~200行`

**涉及文件（新建）：**
- `test/.../skill/SkillSystemTest.java`

**测试场景（使用临时目录）：**
- 加载通过门控的技能，注册表非空
- 缺少 env 变量时技能被跳过（warn 日志）
- workspace 技能优先于 bundled 技能
- `buildPromptFragment()` 包含 name/description/location

---

## F13 Memory 记忆系统（关键词 MVP） `[P1]`

**描述：** 读写 MEMORY.md 和每日记忆日志，提供基于关键词的记忆搜索，为 Agent 上下文注入相关记忆。

**可测试性：** 追加记忆后搜索，断言结果包含相关段落；验证每日日志文件按日期归档。

**depends：** F06

---

### T13.1 — MemoryStore `~250行`

**涉及文件（新建）：**
- `memory/MemoryStore.java`

**内容：**
1. 根目录：`~/.openclaw/agents/<agentId>/memory/`
2. `appendToDaily(String agentId, String content)` — 追加到 `YYYY-MM-DD.md`，格式：`\n## <timestamp>\n<content>`
3. `readMemoryMd(String agentId) → String` — 读取 MEMORY.md，不存在时返回空串
4. `readDailyLogs(String agentId, int days) → String` — 读取最近 N 天的日志（默认 2 天：今天+昨天）
5. `writeMemoryMd(String agentId, String content)` — 覆盖写入 MEMORY.md（Memory Flush 使用）

---

### T13.2 — MemoryEngine `~200行`

**涉及文件（新建）：**
- `memory/MemoryEngine.java`
- `memory/MemorySearchResult.java` — snippet(String), source(MEMORY_MD/DAILY_LOG), relevanceScore(double)

**内容（关键词搜索 MVP）：**
1. `search(String agentId, String query, int topK) → List<MemorySearchResult>`
   - 合并 MEMORY.md + 近 2 天日志内容
   - 按段落（`\n## ` 分割）切分
   - 对每个段落计算关键词重叠分（query 分词后计算 term overlap）
   - 返回 topK 最相关段落
2. `buildContextSnippet(List<MemorySearchResult>) → String` — 生成 `<memory>...</memory>` 片段

---

### T13.3 — MemoryEngine 单元测试 `~150行`

**涉及文件（新建）：**
- `test/.../memory/MemoryEngineTest.java`

**测试场景（使用临时目录）：**
- 追加记忆后立即可搜索
- 搜索返回最相关段落（简单关键词重叠）
- query 无匹配时返回空列表
- buildContextSnippet 格式正确

---

## F14 Telegram Channel `[P1]`

**描述：** 通过 Telegram Bot API 接收消息，触发 Agent Turn，将回复分块发送给用户，支持 DM pairing 访问控制。

**可测试性（单元）：** MockWebServer 模拟 Telegram API，验证请求格式和分块逻辑。
**可测试性（集成）：** 标注 `@EnabledIfEnvironmentVariable(named="TELEGRAM_BOT_TOKEN")`。

**depends：** F10, F13

---

### T14.1 — TelegramApiClient `~300行`

**涉及文件（新建）：**
- `channel/telegram/TelegramApiClient.java`

**内容（OkHttp 封装）：**
1. `getUpdates(long offset, int timeout) → List<JsonNode>` — 长轮询
2. `sendMessage(String chatId, String text, String parseMode) → JsonNode`
3. `sendChatAction(String chatId, String action)` — 发送"正在输入..."
4. `answerCallbackQuery(String queryId)` — 按钮回调
5. 统一错误处理（Telegram error code 映射为 ChannelException）

---

### T14.2 — TelegramChannel 消息接收 `~300行`

**涉及文件（新建）：**
- `channel/telegram/TelegramChannel.java`（实现 Channel 接口）

**内容：**
1. `start()` — 启动长轮询 Virtual Thread
2. 轮询 loop：`getUpdates` → 解析 Update → 提取消息 → 标准化为 `ChannelMessage`
3. Update 类型处理：`message`（私信+群组）、`edited_message`（忽略）
4. `channelId()` 返回 `"telegram"`
5. `onMessage(listener)` — 注册监听器

---

### T14.3 — 出站消息处理 `~200行`

**涉及文件（新建）：**
- `channel/telegram/TelegramMessageSender.java`

**内容：**
1. 消息分块（4096 字符，在段落边界分割）
2. Markdown → MarkdownV2 转换（转义 `_`, `*`, `[`, `]`, `(`, `)`, `~`, `` ` ``, `>`, `#`, `+`, `-`, `=`, `|`, `{`, `}`, `.`, `!`）
3. 流式打字效果：收到 TextDeltaEvent 时先发 `typing` action，累积 500 字符后推送一次
4. 发送失败重试（最多 2 次）

---

### T14.4 — DmPolicy pairing 模式 `~250行`

**涉及文件（新建）：**
- `security/DmPolicy.java`
- `security/PairingStore.java` — 持久化待审批/已批准的配对（JSON 文件）

**内容：**
1. `PolicyDecision check(String channelId, String peerId)` → `ALLOW / BLOCK / PENDING`
2. pairing 模式：未知发送者 → 生成 6 位数字码（1 小时有效）→ 回复配对码消息 → 状态设为 PENDING
3. 用户回复码 → 匹配验证 → 状态设为 APPROVED
4. 最多 3 个 PENDING 请求（超出拒绝新请求）

---

### T14.5 — Channel 注册与配置 `~150行`

**涉及文件（新建）：**
- `channel/ChannelRegistry.java` — 注册/获取 Channel，start/stop 所有 Channel
- `gateway/handlers/ChannelHandler.java` — `channels.list` RPC 方法

**修改：**
- `OpenClaw.java` — 启动时从 config 创建并注册 TelegramChannel

---

### T14.6 — Telegram Channel 单元测试 `~200行`

**涉及文件（新建）：**
- `test/.../channel/telegram/TelegramMessageSenderTest.java` — 分块逻辑、MarkdownV2 转义 `~120行`
- `test/.../channel/telegram/TelegramChannelIntegrationTest.java` — `@EnabledIfEnvironmentVariable` `~80行`

---

## F15 端到端消息路由 `[P1]`

**描述：** 打通从 Channel 入站消息到 Agent Turn 再到 Channel 出站回复的完整链路。

**可测试性：** MockChannel 注入消息，MockLlmProvider 返回预设回复，验证全链路消息流向、JSONL 持久化和回复内容。

**depends：** F14

---

### T15.1 — MessageRouter `~200行`

**涉及文件（新建）：**
- `gateway/MessageRouter.java`

**内容：**
1. 监听所有已注册 Channel 的 `onMessage` 事件
2. `route(ChannelMessage msg)` — 解析出 `SessionKey`（基于 dmScope 配置）
3. 检查 `DmPolicy`，BLOCK 则丢弃，PENDING 则发配对提示
4. `SessionManager.getOrCreate(sessionKey)`
5. 构造 `TurnInput`，提交到 `AgentRuntime`

---

### T15.2 — Agent 回复投递 `~200行`

**涉及文件（新建/修改）：**
- `agent/AgentReplyDispatcher.java`

**内容：**
1. 订阅 `AgentEventListener`
2. `TextDeltaEvent` → 缓冲，累积至 Channel 的分块阈值后调用 `Channel.send()`
3. `TurnEndEvent` → 发送最后剩余缓冲内容，清理状态
4. 同时将 AgentEvent 转为 EventFrame 推送给所有已连接的 operator WebSocket 客户端

---

### T15.3 — E2E 集成测试 `~300行`

**涉及文件（新建）：**
- `test/.../e2e/EndToEndTest.java`

**测试场景（MockChannel + MockLlmProvider）：**
- 单轮对话：用户发消息 → Agent 回复 → Channel 收到回复 → JSONL 写入两条记录
- 多轮对话：第二轮包含第一轮历史
- 工具调用：LLM 返回 bash 工具调用 → 执行 → 结果回传 → LLM 继续回复
- DM pairing：未知用户触发配对流程
- 并发：2 个不同 Session 同时进行 turn，互不干扰

---

## 附录：Feature 依赖图

```
F01  F02  F07
│    │    │
│    ├────┤
│    │    │
│   F03  F08
│    │    │
│   F04   │
│    │    │
│   F05   │
│    │    │
│   F06──►F09
│         │
└────────►F10
          │
    ┌─────┼──────┐
    │     │      │
   F11   F12   F13
    │     └──►  │
    └───────────►F14
                 │
                F15
```

---

## 附录：Task 行数统计

| Feature | Task 数量 | 预估总行数 |
|---------|----------|-----------|
| F01 配置系统 | 3 | ~600 |
| F02 协议帧 | 3 | ~600 |
| F03 Gateway 服务器 | 3 | ~650 |
| F04 握手认证 | 4 | ~850 |
| F05 Session 管理 | 6 | ~1,000 |
| F06 JSONL 持久化 | 3 | ~700 |
| F07 LLM Provider 抽象 | 3 | ~500 |
| F08 Anthropic Provider | 4 | ~1,000 |
| F09 系统提示构建 | 3 | ~700 |
| F10 Agent Turn 循环 | 4 | ~1,100 |
| F11 工具执行框架 | 8 | ~1,500 |
| F12 Skills 系统 | 7 | ~1,350 |
| F13 Memory 系统 | 3 | ~600 |
| F14 Telegram Channel | 6 | ~1,400 |
| F15 E2E 消息路由 | 3 | ~700 |
| **合计** | **67** | **~12,250** |

*注：每个 Task 单独不超过 500 行，跨 Task 的总量反映整体规模。*
