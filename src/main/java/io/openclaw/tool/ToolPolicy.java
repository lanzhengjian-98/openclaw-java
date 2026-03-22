package io.openclaw.tool;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Controls which tools may be executed by the agent.
 *
 * <p>Evaluation order (deny takes precedence):
 * <ol>
 *   <li>If the tool name matches any <em>deny</em> pattern → blocked.</li>
 *   <li>If the allow list is empty → allowed (open policy).</li>
 *   <li>If the tool name matches any <em>allow</em> pattern → allowed.</li>
 *   <li>Otherwise → blocked.</li>
 * </ol>
 *
 * <p>Pattern syntax:
 * <ul>
 *   <li>{@code *}        — matches any tool name</li>
 *   <li>{@code file.*}   — matches any tool whose name starts with {@code "file."}</li>
 *   <li>{@code read_file}— exact match</li>
 * </ul>
 */
public final class ToolPolicy {

    private final List<String> allowPatterns;
    private final List<String> denyPatterns;

    private ToolPolicy(List<String> allow, List<String> deny) {
        this.allowPatterns = List.copyOf(allow);
        this.denyPatterns  = List.copyOf(deny);
    }

    // -------------------------------------------------------------------------
    // Factory methods
    // -------------------------------------------------------------------------

    /** All tools are allowed (no restrictions). */
    public static ToolPolicy allowAll() {
        return new ToolPolicy(List.of(), List.of());
    }

    /** Only the listed tools (exact names or patterns) are allowed. */
    public static ToolPolicy allow(String... patterns) {
        return new ToolPolicy(List.of(patterns), List.of());
    }

    /** All tools allowed except those matching the given patterns. */
    public static ToolPolicy denyOnly(String... patterns) {
        return new ToolPolicy(List.of(), List.of(patterns));
    }

    /** Full control: specify both allow and deny patterns. */
    public static ToolPolicy of(Collection<String> allow, Collection<String> deny) {
        return new ToolPolicy(new ArrayList<>(allow), new ArrayList<>(deny));
    }

    // -------------------------------------------------------------------------
    // Evaluation
    // -------------------------------------------------------------------------

    /**
     * Returns {@code true} if {@code toolName} is permitted by this policy.
     */
    public boolean isAllowed(String toolName) {
        // Deny always wins
        if (matchesAny(toolName, denyPatterns)) return false;
        // Empty allow list ⟹ open (allow all not explicitly denied)
        if (allowPatterns.isEmpty()) return true;
        return matchesAny(toolName, allowPatterns);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static boolean matchesAny(String name, List<String> patterns) {
        for (String pattern : patterns) {
            if (matchesPattern(name, pattern)) return true;
        }
        return false;
    }

    static boolean matchesPattern(String name, String pattern) {
        if ("*".equals(pattern)) return true;
        if (pattern.endsWith("*")) {
            String prefix = pattern.substring(0, pattern.length() - 1);
            return name.startsWith(prefix);
        }
        return name.equals(pattern);
    }
}
