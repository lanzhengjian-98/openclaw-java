package io.openclaw.skill;

import org.yaml.snakeyaml.Yaml;

import java.util.List;
import java.util.Map;

/**
 * Parses a Markdown skill file that begins with a YAML frontmatter block.
 *
 * <p>Expected file format:
 * <pre>
 * ---
 * name: calendar
 * description: Manage calendar events
 * bins: [gcal]
 * env: [GOOGLE_API_KEY]
 * os: [linux, macos]
 * ---
 *
 * Markdown body...
 * </pre>
 *
 * <p>Files that do not start with {@code ---} are rejected with an
 * {@link IllegalArgumentException}. Missing optional fields default to empty
 * lists / empty string. A missing {@code name} field is an error.
 */
public final class SkillParser {

    private static final String FENCE = "---";

    private SkillParser() {}

    /**
     * Parses {@code content} into a {@link SkillMeta}.
     *
     * @param content the full text of the skill file
     * @return parsed metadata
     * @throws IllegalArgumentException if the file is malformed or missing required fields
     */
    public static SkillMeta parse(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Skill file is empty");
        }

        String trimmed = content.stripLeading();
        if (!trimmed.startsWith(FENCE)) {
            throw new IllegalArgumentException("Skill file must start with '---' frontmatter");
        }

        // Find closing ---
        int start = trimmed.indexOf('\n') + 1;          // after first ---\n
        int end   = trimmed.indexOf('\n' + FENCE, start);
        if (end < 0) {
            throw new IllegalArgumentException("Skill file frontmatter is not closed with '---'");
        }

        String yamlText = trimmed.substring(start, end).strip();
        String body     = trimmed.substring(end + 1 + FENCE.length()).stripLeading();

        // Parse YAML
        Map<String, Object> fm;
        try {
            fm = new Yaml().load(yamlText);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid YAML frontmatter: " + e.getMessage(), e);
        }
        if (fm == null) fm = Map.of();

        String name = stringField(fm, "name");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Skill frontmatter missing required field: name");
        }

        return new SkillMeta(
            name,
            stringField(fm, "description", ""),
            listField(fm, "bins"),
            listField(fm, "env"),
            listField(fm, "os"),
            body
        );
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static String stringField(Map<String, Object> fm, String key) {
        Object v = fm.get(key);
        return v != null ? v.toString() : null;
    }

    private static String stringField(Map<String, Object> fm, String key, String def) {
        String v = stringField(fm, key);
        return v != null ? v : def;
    }

    @SuppressWarnings("unchecked")
    private static List<String> listField(Map<String, Object> fm, String key) {
        Object v = fm.get(key);
        if (v == null) return List.of();
        if (v instanceof List<?> list) {
            return list.stream().map(Object::toString).toList();
        }
        // Scalar value → single-element list
        return List.of(v.toString());
    }
}
