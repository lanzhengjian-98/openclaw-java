package io.openclaw.skill;

import java.util.List;

/**
 * Parsed metadata from a Markdown skill file's YAML frontmatter.
 *
 * <p>Example skill file:
 * <pre>
 * ---
 * name: calendar
 * description: Manage calendar events
 * bins:
 *   - gcal
 * env:
 *   - GOOGLE_API_KEY
 * os:
 *   - linux
 *   - macos
 * ---
 *
 * ## Calendar
 * Use this skill to add and list calendar events...
 * </pre>
 *
 * @param name        unique skill identifier
 * @param description short human-readable summary (shown in system prompt)
 * @param bins        binary names that must be on PATH (empty = no requirement)
 * @param env         env-var names that must be set (empty = no requirement)
 * @param os          allowed OS names — "linux", "macos", "windows"
 *                    (empty = all OS supported)
 * @param body        the Markdown text following the closing {@code ---}
 */
public record SkillMeta(
        String       name,
        String       description,
        List<String> bins,
        List<String> env,
        List<String> os,
        String       body) {

    public SkillMeta {
        bins = bins != null ? List.copyOf(bins) : List.of();
        env  = env  != null ? List.copyOf(env)  : List.of();
        os   = os   != null ? List.copyOf(os)   : List.of();
        body = body != null ? body : "";
    }
}
