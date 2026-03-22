package io.openclaw.llm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A fully-specified request to an {@link LlmProvider}.
 *
 * <p>Use {@link Builder} to construct:
 * <pre>
 *   LlmRequest req = LlmRequest.builder()
 *       .model("claude-sonnet-4-6")
 *       .maxTokens(4096)
 *       .systemPrompt("You are a helpful assistant.")
 *       .message(LlmMessage.user("Hello!"))
 *       .build();
 * </pre>
 */
public final class LlmRequest {

    private final String            model;
    private final int               maxTokens;
    private final String            systemPrompt;
    private final List<LlmMessage>  messages;
    private final List<ToolDefinition> tools;

    private LlmRequest(Builder b) {
        this.model        = b.model;
        this.maxTokens    = b.maxTokens;
        this.systemPrompt = b.systemPrompt;
        this.messages     = Collections.unmodifiableList(new ArrayList<>(b.messages));
        this.tools        = Collections.unmodifiableList(new ArrayList<>(b.tools));
    }

    public String             getModel()        { return model;        }
    public int                getMaxTokens()    { return maxTokens;    }
    public String             getSystemPrompt() { return systemPrompt; }
    public List<LlmMessage>   getMessages()     { return messages;     }
    public List<ToolDefinition> getTools()      { return tools;        }

    public static Builder builder() { return new Builder(); }

    // -------------------------------------------------------------------------
    // Builder
    // -------------------------------------------------------------------------

    public static final class Builder {

        private String              model        = "";
        private int                 maxTokens    = 4096;
        private String              systemPrompt = null;
        private final List<LlmMessage>    messages = new ArrayList<>();
        private final List<ToolDefinition> tools   = new ArrayList<>();

        private Builder() {}

        public Builder model(String model)              { this.model        = model;        return this; }
        public Builder maxTokens(int maxTokens)         { this.maxTokens    = maxTokens;    return this; }
        public Builder systemPrompt(String prompt)      { this.systemPrompt = prompt;       return this; }
        public Builder message(LlmMessage message)      { messages.add(message);            return this; }
        public Builder messages(List<LlmMessage> msgs)  { messages.addAll(msgs);            return this; }
        public Builder tool(ToolDefinition tool)        { tools.add(tool);                  return this; }
        public Builder tools(List<ToolDefinition> tools){ this.tools.addAll(tools);         return this; }

        public LlmRequest build() {
            if (model.isBlank()) throw new IllegalStateException("model must not be blank");
            if (maxTokens <= 0)  throw new IllegalStateException("maxTokens must be > 0");
            if (messages.isEmpty()) throw new IllegalStateException("at least one message is required");
            return new LlmRequest(this);
        }
    }
}
