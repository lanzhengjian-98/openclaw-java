package io.openclaw.skill;

import java.nio.file.Path;

/**
 * A skill that has passed the {@link SkillGate} and is ready to use.
 *
 * @param meta     parsed metadata and body
 * @param priority load priority — higher overrides lower when names collide
 *                 (1=bundled, 2=user-global, 3=project-local)
 * @param source   filesystem path of the source file (may be {@code null} for classpath)
 */
public record LoadedSkill(SkillMeta meta, int priority, Path source) {

    /** Returns the Markdown snippet injected into the agent's system prompt. */
    public String promptSnippet() {
        StringBuilder sb = new StringBuilder();
        sb.append("### ").append(meta.name()).append("\n");
        if (meta.description() != null && !meta.description().isBlank()) {
            sb.append(meta.description()).append("\n\n");
        }
        if (!meta.body().isBlank()) {
            sb.append(meta.body().strip()).append("\n");
        }
        return sb.toString();
    }
}
