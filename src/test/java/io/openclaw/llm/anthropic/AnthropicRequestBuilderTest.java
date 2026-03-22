package io.openclaw.llm.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.llm.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnthropicRequestBuilderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // -------------------------------------------------------------------------
    // Basic fields
    // -------------------------------------------------------------------------

    @Test
    void basicFieldsAreMapped() {
        LlmRequest req = LlmRequest.builder()
            .model("claude-sonnet-4-6")
            .maxTokens(1024)
            .message(LlmMessage.user("hello"))
            .build();

        ObjectNode body = AnthropicRequestBuilder.build(req);

        assertEquals("claude-sonnet-4-6", body.get("model").asText());
        assertEquals(1024,                body.get("max_tokens").asInt());
        assertTrue(body.get("stream").asBoolean());
    }

    @Test
    void systemPromptIsIncluded() {
        LlmRequest req = LlmRequest.builder()
            .model("m").maxTokens(100).systemPrompt("Be helpful.")
            .message(LlmMessage.user("hi")).build();

        ObjectNode body = AnthropicRequestBuilder.build(req);
        assertEquals("Be helpful.", body.get("system").asText());
    }

    @Test
    void nullSystemPromptIsOmitted() {
        LlmRequest req = LlmRequest.builder()
            .model("m").maxTokens(100)
            .message(LlmMessage.user("hi")).build();

        assertFalse(AnthropicRequestBuilder.build(req).has("system"));
    }

    @Test
    void blankSystemPromptIsOmitted() {
        LlmRequest req = LlmRequest.builder()
            .model("m").maxTokens(100).systemPrompt("   ")
            .message(LlmMessage.user("hi")).build();

        assertFalse(AnthropicRequestBuilder.build(req).has("system"));
    }

    // -------------------------------------------------------------------------
    // Messages
    // -------------------------------------------------------------------------

    @Test
    void singleTextMessageUsesStringShorthand() {
        LlmRequest req = LlmRequest.builder()
            .model("m").maxTokens(100)
            .message(LlmMessage.user("Hello!")).build();

        JsonNode msg = AnthropicRequestBuilder.build(req).get("messages").get(0);
        assertEquals("user",   msg.get("role").asText());
        assertEquals("Hello!", msg.get("content").asText());
    }

    @Test
    void multiBlockMessageUsesArrayForm() {
        LlmMessage msg = LlmMessage.assistant(List.of(
            new ContentBlock.Text("Part A"),
            new ContentBlock.Text("Part B")
        ));
        LlmRequest req = LlmRequest.builder().model("m").maxTokens(100).message(msg).build();

        JsonNode content = AnthropicRequestBuilder.build(req).get("messages").get(0).get("content");
        assertTrue(content.isArray());
        assertEquals(2, content.size());
        assertEquals("text",   content.get(0).get("type").asText());
        assertEquals("Part A", content.get(0).get("text").asText());
    }

    @Test
    void toolUseBlockIsMapped() {
        var input = MAPPER.createObjectNode().put("path", "/tmp/x");
        LlmMessage msg = LlmMessage.assistant(List.of(new ContentBlock.ToolUse("c1", "read_file", input)));
        LlmRequest req = LlmRequest.builder().model("m").maxTokens(100).message(msg).build();

        JsonNode block = AnthropicRequestBuilder.build(req).get("messages").get(0).get("content").get(0);
        assertEquals("tool_use",  block.get("type").asText());
        assertEquals("c1",        block.get("id").asText());
        assertEquals("read_file", block.get("name").asText());
        assertEquals("/tmp/x",    block.get("input").get("path").asText());
    }

    @Test
    void toolResultBlockIsMapped() {
        LlmMessage msg = LlmMessage.toolResult("c1", false, "file contents");
        LlmRequest req = LlmRequest.builder().model("m").maxTokens(100).message(msg).build();

        JsonNode block = AnthropicRequestBuilder.build(req).get("messages").get(0).get("content").get(0);
        assertEquals("tool_result",   block.get("type").asText());
        assertEquals("c1",            block.get("tool_use_id").asText());
        assertFalse(block.get("is_error").asBoolean());
        assertEquals("file contents", block.get("content").asText());
    }

    @Test
    void messagesAreInOrder() {
        LlmRequest req = LlmRequest.builder().model("m").maxTokens(100)
            .message(LlmMessage.user("q"))
            .message(LlmMessage.assistant("a"))
            .build();

        JsonNode msgs = AnthropicRequestBuilder.build(req).get("messages");
        assertEquals("user",      msgs.get(0).get("role").asText());
        assertEquals("assistant", msgs.get(1).get("role").asText());
    }

    // -------------------------------------------------------------------------
    // Tools
    // -------------------------------------------------------------------------

    @Test
    void toolsArrayIsIncludedWhenPresent() {
        var schema = MAPPER.createObjectNode().put("type", "object");
        ToolDefinition tool = new ToolDefinition("bash", "Run a shell command", schema);

        LlmRequest req = LlmRequest.builder().model("m").maxTokens(100)
            .message(LlmMessage.user("hi")).tool(tool).build();

        JsonNode tools = AnthropicRequestBuilder.build(req).get("tools");
        assertNotNull(tools);
        assertEquals(1, tools.size());
        assertEquals("bash",             tools.get(0).get("name").asText());
        assertEquals("Run a shell command", tools.get(0).get("description").asText());
        assertEquals("object",           tools.get(0).get("input_schema").get("type").asText());
    }

    @Test
    void toolsFieldIsAbsentWhenEmpty() {
        LlmRequest req = LlmRequest.builder().model("m").maxTokens(100)
            .message(LlmMessage.user("hi")).build();

        assertFalse(AnthropicRequestBuilder.build(req).has("tools"));
    }
}
