package io.openclaw.skill;

/**
 * Contract for all OpenClaw skills.
 *
 * <p>A skill is a named, callable capability that the AI agent can invoke.
 * Skills are registered in the {@link SkillRegistry} and can be triggered
 * via the Gateway {@code skill.invoke} message type or by the agent runtime.
 */
public interface Skill {

    /** Unique skill name, e.g. {@code "web.search"} or {@code "system.time"}. */
    String getName();

    /** Human-readable description shown to the AI model. */
    String getDescription();

    /**
     * Execute the skill with the given input and return a result string.
     *
     * @param input raw input text or JSON payload
     * @return result text to send back to the caller
     */
    String execute(String input);
}
