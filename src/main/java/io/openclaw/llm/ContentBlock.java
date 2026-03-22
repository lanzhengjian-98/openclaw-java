package io.openclaw.llm;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * A typed content block inside an {@link LlmMessage}.
 *
 * <ul>
 *   <li>{@link Text}       — plain text</li>
 *   <li>{@link ToolUse}    — tool invocation emitted by the assistant</li>
 *   <li>{@link ToolResult} — result returned by the tool executor</li>
 * </ul>
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type", visible = true)
@JsonSubTypes({
    @JsonSubTypes.Type(value = ContentBlock.Text.class,       name = "text"),
    @JsonSubTypes.Type(value = ContentBlock.ToolUse.class,    name = "tool_use"),
    @JsonSubTypes.Type(value = ContentBlock.ToolResult.class, name = "tool_result"),
})
public sealed interface ContentBlock
        permits ContentBlock.Text, ContentBlock.ToolUse, ContentBlock.ToolResult {

    /** Plain text content. */
    record Text(String text) implements ContentBlock {}

    /** A tool call requested by the assistant. */
    record ToolUse(String id, String name, JsonNode input) implements ContentBlock {}

    /**
     * The result of executing a tool, sent back to the model.
     *
     * @param toolUseId correlates with {@link ToolUse#id()}
     * @param isError   {@code true} if execution failed
     * @param content   textual result or error message
     */
    record ToolResult(String toolUseId, boolean isError, String content) implements ContentBlock {}
}
