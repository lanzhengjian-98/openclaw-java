package io.openclaw.llm;

import java.util.List;

/**
 * A single message in an LLM conversation turn.
 *
 * <p>Factory methods cover the common cases; construct directly for multi-block messages.
 */
public record LlmMessage(MessageRole role, List<ContentBlock> content) {

    /** Defensive copy of content list. */
    public LlmMessage(MessageRole role, List<ContentBlock> content) {
        this.role    = role;
        this.content = List.copyOf(content);
    }

    // -------------------------------------------------------------------------
    // Factory helpers
    // -------------------------------------------------------------------------

    public static LlmMessage user(String text) {
        return new LlmMessage(MessageRole.USER, List.of(new ContentBlock.Text(text)));
    }

    public static LlmMessage assistant(String text) {
        return new LlmMessage(MessageRole.ASSISTANT, List.of(new ContentBlock.Text(text)));
    }

    public static LlmMessage assistant(List<ContentBlock> blocks) {
        return new LlmMessage(MessageRole.ASSISTANT, blocks);
    }

    public static LlmMessage toolResult(String toolUseId, boolean isError, String content) {
        return new LlmMessage(
            MessageRole.USER,
            List.of(new ContentBlock.ToolResult(toolUseId, isError, content)));
    }

    // -------------------------------------------------------------------------
    // Convenience
    // -------------------------------------------------------------------------

    /** Returns the concatenated text from all {@link ContentBlock.Text} blocks. */
    public String textContent() {
        StringBuilder sb = new StringBuilder();
        for (ContentBlock block : content) {
            if (block instanceof ContentBlock.Text t) sb.append(t.text());
        }
        return sb.toString();
    }
}
