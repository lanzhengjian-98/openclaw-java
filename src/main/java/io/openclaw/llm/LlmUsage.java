package io.openclaw.llm;

/** Token usage reported at the end of a generation. */
public record LlmUsage(int inputTokens, int outputTokens) {

    public static final LlmUsage ZERO = new LlmUsage(0, 0);

    public LlmUsage add(LlmUsage other) {
        return new LlmUsage(inputTokens + other.inputTokens, outputTokens + other.outputTokens);
    }
}
