package io.openclaw.config;

/**
 * API credentials for each supported LLM provider.
 * API keys can also be supplied via environment variables (highest priority).
 */
public class LlmConfig {

    private ProviderConfig anthropic = new ProviderConfig();
    private ProviderConfig openai    = new ProviderConfig();
    private ProviderConfig qwen      = new ProviderConfig();

    public ProviderConfig getAnthropic() { return anthropic; }
    public void setAnthropic(ProviderConfig anthropic) { this.anthropic = anthropic; }

    public ProviderConfig getOpenai() { return openai; }
    public void setOpenai(ProviderConfig openai) { this.openai = openai; }

    public ProviderConfig getQwen() { return qwen; }
    public void setQwen(ProviderConfig qwen) { this.qwen = qwen; }

    /** Per-provider credentials. */
    public static class ProviderConfig {
        /** API key. Overridden by env vars (DASHSCOPE_API_KEY / ANTHROPIC_API_KEY). */
        private String apiKey = "";

        /**
         * Optional API base URL override.
         * If empty, the provider uses its built-in default endpoint.
         * Example: "https://coding.dashscope.aliyuncs.com/v1"
         */
        private String baseUrl = "";

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    }
}
