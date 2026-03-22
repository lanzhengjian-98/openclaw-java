package io.openclaw.llm.qwen;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.llm.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QwenRequestBuilderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static LlmRequest simpleRequest(String text) {
        return LlmRequest.builder()
            .model("qwen-max")
            .maxTokens(1024)
            .message(LlmMessage.user(text))
            .build();
    }

    // -----------------------------------------------------------------------
    // Basic structure
    // -----------------------------------------------------------------------

    @Test
    void build_setsModelAndMaxTokens() {
        ObjectNode body = QwenRequestBuilder.build(simpleRequest("hello"));
        assertEquals("qwen-max", body.get("model").asText());
        assertEquals(1024,       body.get("max_tokens").asInt());
        assertTrue(body.get("stream").asBoolean());
    }

    @Test
    void build_includesSystemPrompt_asFirstMessage() {
        LlmRequest req = LlmRequest.builder()
            .model("qwen-max").maxTokens(512)
            .systemPrompt("You are a test bot.")
            .message(LlmMessage.user("hi"))
            .build();
        ObjectNode body = QwenRequestBuilder.build(req);
        JsonNode messages = body.get("messages");
        assertEquals("system", messages.get(0).get("role").asText());
        assertEquals("You are a test bot.", messages.get(0).get("content").asText());
    }

    @Test
    void build_noSystemPrompt_skipsSystemMessage() {
        ObjectNode body = QwenRequestBuilder.build(simpleRequest("hi"));
        JsonNode first = body.get("messages").get(0);
        assertEquals("user", first.get("role").asText());
    }

    // -----------------------------------------------------------------------
    // User messages
    // -----------------------------------------------------------------------

    @Test
    void build_userTextMessage() {
        ObjectNode body = QwenRequestBuilder.build(simpleRequest("hello"));
        JsonNode msg = body.get("messages").get(0);
        assertEquals("user",  msg.get("role").asText());
        assertEquals("hello", msg.get("content").asText());
    }

    @Test
    void build_toolResult_becomeToolRoleMessage() throws Exception {
        LlmMessage toolResult = LlmMessage.toolResult("call_abc", false, "file contents");
        LlmRequest req = LlmRequest.builder()
            .model("qwen-max").maxTokens(512)
            .message(toolResult)
            .build();
        ObjectNode body = QwenRequestBuilder.build(req);
        JsonNode msg = body.get("messages").get(0);
        assertEquals("tool",          msg.get("role").asText());
        assertEquals("call_abc",      msg.get("tool_call_id").asText());
        assertEquals("file contents", msg.get("content").asText());
    }

    @Test
    void build_toolResult_isError_prependsErrorPrefix() {
        LlmMessage toolResult = LlmMessage.toolResult("call_abc", true, "file not found");
        LlmRequest req = LlmRequest.builder()
            .model("qwen-max").maxTokens(512)
            .message(toolResult)
            .build();
        ObjectNode body = QwenRequestBuilder.build(req);
        JsonNode msg = body.get("messages").get(0);
        assertTrue(msg.get("content").asText().startsWith("[error]"));
    }

    // -----------------------------------------------------------------------
    // Assistant messages
    // -----------------------------------------------------------------------

    @Test
    void build_assistantTextMessage() {
        LlmRequest req = LlmRequest.builder()
            .model("qwen-max").maxTokens(512)
            .message(LlmMessage.assistant("I can help."))
            .build();
        ObjectNode body = QwenRequestBuilder.build(req);
        JsonNode msg = body.get("messages").get(0);
        assertEquals("assistant",  msg.get("role").asText());
        assertEquals("I can help.", msg.get("content").asText());
    }

    @Test
    void build_assistantWithToolUse_hasToolCallsArray() throws Exception {
        JsonNode schema = MAPPER.readTree("{\"type\":\"object\",\"properties\":{}}");
        ContentBlock.ToolUse toolUse = new ContentBlock.ToolUse("call_1", "read_file", schema);
        LlmMessage assistantMsg = LlmMessage.assistant(List.of(toolUse));
        LlmRequest req = LlmRequest.builder()
            .model("qwen-max").maxTokens(512)
            .message(assistantMsg)
            .build();
        ObjectNode body = QwenRequestBuilder.build(req);
        JsonNode msg = body.get("messages").get(0);
        assertEquals("assistant", msg.get("role").asText());
        assertTrue(msg.get("content").isNull());
        JsonNode toolCalls = msg.get("tool_calls");
        assertNotNull(toolCalls);
        assertEquals(1, toolCalls.size());
        assertEquals("call_1",    toolCalls.get(0).get("id").asText());
        assertEquals("function",  toolCalls.get(0).get("type").asText());
        assertEquals("read_file", toolCalls.get(0).get("function").get("name").asText());
    }

    // -----------------------------------------------------------------------
    // Tools
    // -----------------------------------------------------------------------

    @Test
    void build_withTools_includesToolsArray() throws Exception {
        JsonNode schema = MAPPER.readTree("{\"type\":\"object\",\"properties\":{\"path\":{\"type\":\"string\"}}}");
        ToolDefinition td = new ToolDefinition("read_file", "Read a file", schema);
        LlmRequest req = LlmRequest.builder()
            .model("qwen-max").maxTokens(512)
            .tool(td)
            .message(LlmMessage.user("hi"))
            .build();
        ObjectNode body = QwenRequestBuilder.build(req);
        JsonNode tools = body.get("tools");
        assertNotNull(tools);
        assertEquals(1, tools.size());
        assertEquals("function",  tools.get(0).get("type").asText());
        assertEquals("read_file", tools.get(0).get("function").get("name").asText());
        assertEquals("Read a file", tools.get(0).get("function").get("description").asText());
    }

    @Test
    void build_noTools_omitsToolsArray() {
        ObjectNode body = QwenRequestBuilder.build(simpleRequest("hi"));
        assertNull(body.get("tools"));
    }
}
