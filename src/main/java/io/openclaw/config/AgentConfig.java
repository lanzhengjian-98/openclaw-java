package io.openclaw.config;

/**
 * Configuration for the Agent runtime (LLM provider, model selection, context limits).
 */
public class AgentConfig {

    /** LLM provider id: "anthropic", "openai", etc. */
    private String provider = "anthropic";

    /** Model identifier passed to the provider. */
    private String model = "claude-opus-4-6";

    /** Chain-of-thought depth: minimal | low | medium | high | xhigh */
    private String thinkingLevel = "medium";

    /** Max number of historical messages to include in context (0 = unlimited). */
    private int historyLimit = 100;

    /** Max output tokens per LLM request. */
    private int maxTokens = 8192;

    /** System prompt that defines the agent's core personality and instructions. */
    private String basePrompt =
        "You are Claw, a helpful personal AI assistant. " +
        "Be concise, accurate, and thoughtful in your responses.";

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public String getThinkingLevel() { return thinkingLevel; }
    public void setThinkingLevel(String thinkingLevel) { this.thinkingLevel = thinkingLevel; }

    public int getHistoryLimit() { return historyLimit; }
    public void setHistoryLimit(int historyLimit) { this.historyLimit = historyLimit; }

    public int getMaxTokens() { return maxTokens; }
    public void setMaxTokens(int maxTokens) { this.maxTokens = maxTokens; }

    public String getBasePrompt() { return basePrompt; }
    public void setBasePrompt(String basePrompt) { this.basePrompt = basePrompt; }
}
