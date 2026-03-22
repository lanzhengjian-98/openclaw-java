package io.openclaw.llm;

/** Reason why the LLM stopped generating. */
public enum StopReason {
    /** Model finished naturally. */
    END_TURN,
    /** Model emitted one or more tool calls. */
    TOOL_USE,
    /** Hit the {@code maxTokens} limit. */
    MAX_TOKENS,
    /** A stop sequence was matched. */
    STOP_SEQUENCE
}
