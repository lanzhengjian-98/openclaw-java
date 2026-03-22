package io.openclaw.agent;

import io.openclaw.llm.ToolDefinition;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Assembles the system prompt from multiple sources in {@link AgentContext}.
 *
 * <p>Section order (sections are omitted when empty):
 * <ol>
 *   <li>Base personality / instructions</li>
 *   <li>Agent identity block (name + ID)</li>
 *   <li>Current date/time</li>
 *   <li>Available tools summary</li>
 *   <li>Skills</li>
 *   <li>Memory context</li>
 * </ol>
 */
public final class SystemPromptBuilder {

    private static final DateTimeFormatter TIME_FMT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z");

    private SystemPromptBuilder() {}

    /**
     * Builds and returns the assembled system prompt string.
     *
     * @param ctx the agent context for this turn
     * @return the fully assembled system prompt (never null, may be empty)
     */
    public static String build(AgentContext ctx) {
        StringBuilder sb = new StringBuilder();

        appendSection(sb, ctx.getBasePrompt());
        appendIdentity(sb, ctx);
        appendTime(sb, ctx);
        appendTools(sb, ctx.getTools());
        appendSkills(sb, ctx.getSkillSnippets());
        appendMemory(sb, ctx.getMemorySnippet());

        return sb.toString().strip();
    }

    // -------------------------------------------------------------------------
    // Sections
    // -------------------------------------------------------------------------

    private static void appendIdentity(StringBuilder sb, AgentContext ctx) {
        if (ctx.getAgentName() == null && ctx.getAgentId() == null) return;
        sb.append("\n\n## Identity\n");
        if (ctx.getAgentName() != null && !ctx.getAgentName().isBlank()) {
            sb.append("Name: ").append(ctx.getAgentName()).append("\n");
        }
        if (ctx.getAgentId() != null && !ctx.getAgentId().isBlank()) {
            sb.append("Agent ID: ").append(ctx.getAgentId()).append("\n");
        }
    }

    private static void appendTime(StringBuilder sb, AgentContext ctx) {
        if (ctx.getCurrentTime() == null) return;
        sb.append("\n## Current Time\n");
        sb.append(ctx.getCurrentTime().format(TIME_FMT)).append("\n");
    }

    private static void appendTools(StringBuilder sb, List<ToolDefinition> tools) {
        if (tools == null || tools.isEmpty()) return;
        sb.append("\n## Available Tools\n");
        for (ToolDefinition tool : tools) {
            sb.append("- **").append(tool.name()).append("**");
            if (tool.description() != null && !tool.description().isBlank()) {
                sb.append(": ").append(tool.description());
            }
            sb.append("\n");
        }
    }

    private static void appendSkills(StringBuilder sb, List<String> snippets) {
        if (snippets == null || snippets.isEmpty()) return;
        sb.append("\n## Skills\n");
        for (String snippet : snippets) {
            if (snippet != null && !snippet.isBlank()) {
                sb.append(snippet.strip()).append("\n\n");
            }
        }
    }

    private static void appendMemory(StringBuilder sb, String memory) {
        if (memory == null || memory.isBlank()) return;
        sb.append("\n## Memory\n");
        sb.append(memory.strip()).append("\n");
    }

    private static void appendSection(StringBuilder sb, String text) {
        if (text == null || text.isBlank()) return;
        sb.append(text.strip());
    }
}
