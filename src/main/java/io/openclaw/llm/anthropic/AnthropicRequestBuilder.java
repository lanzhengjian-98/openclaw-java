package io.openclaw.llm.anthropic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.llm.*;

/**
 * Converts an {@link LlmRequest} into the JSON body expected by the
 * Anthropic Messages API.
 *
 * @see <a href="https://docs.anthropic.com/en/api/messages">Anthropic Messages API</a>
 */
final class AnthropicRequestBuilder {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AnthropicRequestBuilder() {}

    /**
     * Builds the POST body for {@code POST /v1/messages}.
     * {@code "stream": true} is always included.
     */
    static ObjectNode build(LlmRequest request) {
        ObjectNode body = MAPPER.createObjectNode();
        body.put("model",      request.getModel());
        body.put("max_tokens", request.getMaxTokens());
        body.put("stream",     true);

        if (request.getSystemPrompt() != null && !request.getSystemPrompt().isBlank()) {
            body.put("system", request.getSystemPrompt());
        }

        ArrayNode messages = body.putArray("messages");
        for (LlmMessage msg : request.getMessages()) {
            messages.add(buildMessage(msg));
        }

        if (!request.getTools().isEmpty()) {
            ArrayNode tools = body.putArray("tools");
            for (ToolDefinition tool : request.getTools()) {
                tools.add(buildTool(tool));
            }
        }

        return body;
    }

    // -------------------------------------------------------------------------
    // Message
    // -------------------------------------------------------------------------

    private static ObjectNode buildMessage(LlmMessage msg) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("role", msg.role().name().toLowerCase());

        // Single text block → use string shorthand; otherwise use array form
        if (msg.content().size() == 1 && msg.content().get(0) instanceof ContentBlock.Text t) {
            node.put("content", t.text());
        } else {
            ArrayNode content = node.putArray("content");
            for (ContentBlock block : msg.content()) {
                content.add(buildContentBlock(block));
            }
        }
        return node;
    }

    // -------------------------------------------------------------------------
    // Content block
    // -------------------------------------------------------------------------

    private static ObjectNode buildContentBlock(ContentBlock block) {
        ObjectNode node = MAPPER.createObjectNode();
        switch (block) {
            case ContentBlock.Text t -> {
                node.put("type", "text");
                node.put("text", t.text());
            }
            case ContentBlock.ToolUse u -> {
                node.put("type",  "tool_use");
                node.put("id",    u.id());
                node.put("name",  u.name());
                node.set("input", u.input() != null ? u.input() : MAPPER.createObjectNode());
            }
            case ContentBlock.ToolResult r -> {
                node.put("type",        "tool_result");
                node.put("tool_use_id", r.toolUseId());
                node.put("is_error",    r.isError());
                node.put("content",     r.content());
            }
        }
        return node;
    }

    // -------------------------------------------------------------------------
    // Tool definition
    // -------------------------------------------------------------------------

    private static ObjectNode buildTool(ToolDefinition tool) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("name",        tool.name());
        node.put("description", tool.description());
        node.set("input_schema",
            tool.inputSchema() != null ? tool.inputSchema() : MAPPER.createObjectNode());
        return node;
    }
}
