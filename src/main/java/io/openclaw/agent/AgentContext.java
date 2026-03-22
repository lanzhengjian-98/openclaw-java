package io.openclaw.agent;

import io.openclaw.llm.ToolDefinition;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * All contextual data required to build a system prompt for one agent turn.
 *
 * <p>Use {@link Builder} to construct:
 * <pre>
 *   AgentContext ctx = AgentContext.builder()
 *       .agentId("main")
 *       .agentName("Claw")
 *       .basePrompt("You are a helpful assistant.")
 *       .tool(readFileTool)
 *       .skillSnippet(calendarSkillMarkdown)
 *       .build();
 * </pre>
 */
public final class AgentContext {

    private final String            agentId;
    private final String            agentName;
    private final String            model;            // LLM model identifier
    private final String            basePrompt;       // core personality / instructions
    private final List<ToolDefinition> tools;         // tools available in this turn
    private final List<String>      skillSnippets;    // rendered Markdown skill descriptions
    private final String            memorySnippet;    // relevant memories (may be null)
    private final ZonedDateTime     currentTime;

    private AgentContext(Builder b) {
        this.agentId        = b.agentId;
        this.agentName      = b.agentName;
        this.model          = b.model;
        this.basePrompt     = b.basePrompt;
        this.tools          = Collections.unmodifiableList(new ArrayList<>(b.tools));
        this.skillSnippets  = Collections.unmodifiableList(new ArrayList<>(b.skillSnippets));
        this.memorySnippet  = b.memorySnippet;
        this.currentTime    = b.currentTime != null ? b.currentTime : ZonedDateTime.now();
    }

    public String              getAgentId()       { return agentId;       }
    public String              getAgentName()     { return agentName;     }
    public String              getModel()         { return model;         }
    public String              getBasePrompt()    { return basePrompt;    }
    public List<ToolDefinition> getTools()        { return tools;         }
    public List<String>        getSkillSnippets() { return skillSnippets; }
    public String              getMemorySnippet() { return memorySnippet; }
    public ZonedDateTime       getCurrentTime()   { return currentTime;   }

    public static Builder builder() { return new Builder(); }

    // -------------------------------------------------------------------------
    // Builder
    // -------------------------------------------------------------------------

    public static final class Builder {

        private String              agentId       = "default";
        private String              agentName     = "Assistant";
        private String              model         = "claude-sonnet-4-6";
        private String              basePrompt    = "";
        private final List<ToolDefinition> tools  = new ArrayList<>();
        private final List<String> skillSnippets  = new ArrayList<>();
        private String              memorySnippet = null;
        private ZonedDateTime       currentTime   = null;

        private Builder() {}

        public Builder agentId(String agentId)              { this.agentId       = agentId;       return this; }
        public Builder agentName(String agentName)          { this.agentName     = agentName;     return this; }
        public Builder model(String model)                  { this.model         = model;         return this; }
        public Builder basePrompt(String basePrompt)        { this.basePrompt    = basePrompt;    return this; }
        public Builder tool(ToolDefinition tool)            { tools.add(tool);                    return this; }
        public Builder tools(List<ToolDefinition> tools)    { this.tools.addAll(tools);           return this; }
        public Builder skillSnippet(String snippet)         { skillSnippets.add(snippet);         return this; }
        public Builder skillSnippets(List<String> snippets) { skillSnippets.addAll(snippets);     return this; }
        public Builder memorySnippet(String memory)         { this.memorySnippet = memory;        return this; }
        public Builder currentTime(ZonedDateTime time)      { this.currentTime   = time;          return this; }

        public AgentContext build() {
            if (agentId == null || agentId.isBlank()) {
                throw new IllegalStateException("agentId must not be blank");
            }
            return new AgentContext(this);
        }
    }
}
