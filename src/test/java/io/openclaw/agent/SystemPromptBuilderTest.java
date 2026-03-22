package io.openclaw.agent;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import io.openclaw.llm.ToolDefinition;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.*;

class SystemPromptBuilderTest {

    private static final ZonedDateTime FIXED_TIME =
        ZonedDateTime.of(2026, 3, 22, 12, 0, 0, 0, ZoneId.of("UTC"));

    // -------------------------------------------------------------------------
    // Base prompt
    // -------------------------------------------------------------------------

    @Test
    void basePromptIsIncluded() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").basePrompt("You are helpful.").build();
        assertTrue(SystemPromptBuilder.build(ctx).contains("You are helpful."));
    }

    @Test
    void blankBasePromptProducesNoLeadingBlank() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").basePrompt("").currentTime(FIXED_TIME).build();
        String prompt = SystemPromptBuilder.build(ctx);
        assertFalse(prompt.startsWith("\n"), "Prompt should not start with newline");
    }

    // -------------------------------------------------------------------------
    // Identity
    // -------------------------------------------------------------------------

    @Test
    void identitySectionContainsName() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").agentName("Claw").build();
        assertTrue(SystemPromptBuilder.build(ctx).contains("Claw"));
    }

    @Test
    void identitySectionContainsAgentId() {
        AgentContext ctx = AgentContext.builder().agentId("my-agent-42").build();
        assertTrue(SystemPromptBuilder.build(ctx).contains("my-agent-42"));
    }

    // -------------------------------------------------------------------------
    // Time
    // -------------------------------------------------------------------------

    @Test
    void currentTimeSectionIsPresent() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").currentTime(FIXED_TIME).build();
        String prompt = SystemPromptBuilder.build(ctx);
        assertTrue(prompt.contains("2026-03-22"));
        assertTrue(prompt.contains("UTC"));
    }

    // -------------------------------------------------------------------------
    // Tools
    // -------------------------------------------------------------------------

    @Test
    void toolsAreListed() {
        var schema = JsonNodeFactory.instance.objectNode();
        ToolDefinition tool = new ToolDefinition("read_file", "Read a file from disk", schema);

        AgentContext ctx = AgentContext.builder()
            .agentId("a1").tool(tool).build();
        String prompt = SystemPromptBuilder.build(ctx);

        assertTrue(prompt.contains("read_file"));
        assertTrue(prompt.contains("Read a file from disk"));
    }

    @Test
    void multipleToolsAllListed() {
        var schema = JsonNodeFactory.instance.objectNode();
        AgentContext ctx = AgentContext.builder().agentId("a1")
            .tool(new ToolDefinition("tool_a", "desc a", schema))
            .tool(new ToolDefinition("tool_b", "desc b", schema))
            .build();
        String prompt = SystemPromptBuilder.build(ctx);
        assertTrue(prompt.contains("tool_a"));
        assertTrue(prompt.contains("tool_b"));
    }

    @Test
    void noToolsSectionWhenEmpty() {
        AgentContext ctx = AgentContext.builder().agentId("a1").build();
        assertFalse(SystemPromptBuilder.build(ctx).contains("## Available Tools"));
    }

    // -------------------------------------------------------------------------
    // Skills
    // -------------------------------------------------------------------------

    @Test
    void skillSnippetsAreIncluded() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").skillSnippet("### Calendar\nManage events.").build();
        assertTrue(SystemPromptBuilder.build(ctx).contains("Calendar"));
    }

    @Test
    void multipleSkillsAllIncluded() {
        AgentContext ctx = AgentContext.builder().agentId("a1")
            .skillSnippet("Skill Alpha")
            .skillSnippet("Skill Beta")
            .build();
        String prompt = SystemPromptBuilder.build(ctx);
        assertTrue(prompt.contains("Skill Alpha"));
        assertTrue(prompt.contains("Skill Beta"));
    }

    @Test
    void noSkillsSectionWhenEmpty() {
        AgentContext ctx = AgentContext.builder().agentId("a1").build();
        assertFalse(SystemPromptBuilder.build(ctx).contains("## Skills"));
    }

    // -------------------------------------------------------------------------
    // Memory
    // -------------------------------------------------------------------------

    @Test
    void memorySnippetIsIncluded() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").memorySnippet("User prefers concise answers.").build();
        assertTrue(SystemPromptBuilder.build(ctx).contains("User prefers concise answers."));
    }

    @Test
    void noMemorySectionWhenNull() {
        AgentContext ctx = AgentContext.builder().agentId("a1").build();
        assertFalse(SystemPromptBuilder.build(ctx).contains("## Memory"));
    }

    @Test
    void noMemorySectionWhenBlank() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").memorySnippet("   ").build();
        assertFalse(SystemPromptBuilder.build(ctx).contains("## Memory"));
    }

    // -------------------------------------------------------------------------
    // Section ordering
    // -------------------------------------------------------------------------

    @Test
    void basePromptComesBeforeIdentity() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").agentName("Claw").basePrompt("Be helpful.").build();
        String prompt = SystemPromptBuilder.build(ctx);
        assertTrue(prompt.indexOf("Be helpful.") < prompt.indexOf("Identity"));
    }

    @Test
    void identityComesBeforeTime() {
        AgentContext ctx = AgentContext.builder()
            .agentId("a1").agentName("Claw").currentTime(FIXED_TIME).build();
        String prompt = SystemPromptBuilder.build(ctx);
        assertTrue(prompt.indexOf("Identity") < prompt.indexOf("Current Time"));
    }

    @Test
    void toolsComesBeforeSkills() {
        var schema = JsonNodeFactory.instance.objectNode();
        AgentContext ctx = AgentContext.builder().agentId("a1")
            .tool(new ToolDefinition("bash", "shell", schema))
            .skillSnippet("My Skill")
            .build();
        String prompt = SystemPromptBuilder.build(ctx);
        assertTrue(prompt.indexOf("Available Tools") < prompt.indexOf("Skills"));
    }

    @Test
    void skillsComesBeforeMemory() {
        AgentContext ctx = AgentContext.builder().agentId("a1")
            .skillSnippet("My Skill")
            .memorySnippet("Remember me.")
            .build();
        String prompt = SystemPromptBuilder.build(ctx);
        assertTrue(prompt.indexOf("Skills") < prompt.indexOf("Memory"));
    }

    // -------------------------------------------------------------------------
    // AgentContext builder validation
    // -------------------------------------------------------------------------

    @Test
    void blankAgentIdThrows() {
        assertThrows(IllegalStateException.class, () ->
            AgentContext.builder().agentId("").build());
    }

    @Test
    void defaultAgentIdIsSet() {
        AgentContext ctx = AgentContext.builder().build();
        assertFalse(ctx.getAgentId().isBlank());
    }

    // -------------------------------------------------------------------------
    // Full prompt is never null
    // -------------------------------------------------------------------------

    @Test
    void emptyContextProducesNonNullResult() {
        AgentContext ctx = AgentContext.builder().agentId("a1").build();
        assertNotNull(SystemPromptBuilder.build(ctx));
    }
}
