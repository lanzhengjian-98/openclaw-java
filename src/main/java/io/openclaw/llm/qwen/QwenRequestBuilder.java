package io.openclaw.llm.qwen;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.llm.*;

import java.util.List;

/**
 * Converts an {@link LlmRequest} to the OpenAI-compatible Chat Completions JSON body
 * used by Qwen DashScope.
 *
 * <p>Message mapping:
 * <ul>
 *   <li>USER + Text block → {@code {"role":"user","content":"..."}}</li>
 *   <li>USER + ToolResult block → {@code {"role":"tool","tool_call_id":"...","content":"..."}}</li>
 *   <li>ASSISTANT + Text only → {@code {"role":"assistant","content":"..."}}</li>
 *   <li>ASSISTANT + ToolUse blocks → {@code {"role":"assistant","content":null,"tool_calls":[...]}}</li>
 *   <li>ASSISTANT + Text + ToolUse → {@code {"role":"assistant","content":"...","tool_calls":[...]}}</li>
 * </ul>
 */
final class QwenRequestBuilder {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private QwenRequestBuilder() {}

    static ObjectNode build(LlmRequest req) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("model",      req.getModel());
        root.put("max_tokens", req.getMaxTokens());
        root.put("stream",     true);

        ArrayNode messages = root.putArray("messages");

        // System prompt
        if (req.getSystemPrompt() != null && !req.getSystemPrompt().isBlank()) {
            messages.addObject()
                .put("role",    "system")
                .put("content", req.getSystemPrompt());
        }

        // Conversation history
        for (LlmMessage msg : req.getMessages()) {
            appendMessage(messages, msg);
        }

        // Tool definitions
        List<ToolDefinition> tools = req.getTools();
        if (tools != null && !tools.isEmpty()) {
            ArrayNode toolsNode = root.putArray("tools");
            for (ToolDefinition td : tools) {
                ObjectNode toolNode = toolsNode.addObject();
                toolNode.put("type", "function");
                ObjectNode fn = toolNode.putObject("function");
                fn.put("name",        td.name());
                fn.put("description", td.description());
                fn.set("parameters",  td.inputSchema());
            }
        }

        return root;
    }

    // -------------------------------------------------------------------------
    // Message serialisation
    // -------------------------------------------------------------------------

    private static void appendMessage(ArrayNode messages, LlmMessage msg) {
        List<ContentBlock> blocks = msg.content();

        // Check content types
        boolean hasText = blocks.stream().anyMatch(b -> b instanceof ContentBlock.Text);
        boolean hasToolUse = blocks.stream().anyMatch(b -> b instanceof ContentBlock.ToolUse);
        boolean hasToolResult = blocks.stream().anyMatch(b -> b instanceof ContentBlock.ToolResult);

        if (msg.role() == MessageRole.USER && hasToolResult) {
            // Each ToolResult becomes a separate "tool" role message
            for (ContentBlock block : blocks) {
                if (block instanceof ContentBlock.ToolResult tr) {
                    ObjectNode node = messages.addObject();
                    node.put("role",         "tool");
                    node.put("tool_call_id", tr.toolUseId());
                    node.put("content",      tr.isError() ? "[error] " + tr.content() : tr.content());
                }
            }
        } else if (msg.role() == MessageRole.ASSISTANT && hasToolUse) {
            ObjectNode node = messages.addObject();
            node.put("role", "assistant");
            // text portion (may be null if no text)
            String text = hasText
                ? blocks.stream()
                    .filter(b -> b instanceof ContentBlock.Text)
                    .map(b -> ((ContentBlock.Text) b).text())
                    .reduce("", String::concat)
                : null;
            if (text != null && !text.isBlank()) {
                node.put("content", text);
            } else {
                node.putNull("content");
            }
            // tool_calls array
            ArrayNode toolCalls = node.putArray("tool_calls");
            for (ContentBlock block : blocks) {
                if (block instanceof ContentBlock.ToolUse tu) {
                    ObjectNode tc = toolCalls.addObject();
                    tc.put("id",   tu.id());
                    tc.put("type", "function");
                    ObjectNode fn = tc.putObject("function");
                    fn.put("name",      tu.name());
                    fn.put("arguments", tu.input().toString());
                }
            }
        } else {
            // Plain user or assistant text message
            ObjectNode node = messages.addObject();
            node.put("role",    msg.role() == MessageRole.USER ? "user" : "assistant");
            node.put("content", msg.textContent());
        }
    }
}
