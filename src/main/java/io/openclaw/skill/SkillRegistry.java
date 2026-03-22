package io.openclaw.skill;

import io.openclaw.config.OpenClawConfig;
import io.openclaw.skill.builtin.EchoSkill;
import io.openclaw.skill.builtin.SystemTimeSkill;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.*;

/**
 * Unified registry for both programmatic {@link Skill} implementations and
 * Markdown-based {@link LoadedSkill}s.
 *
 * <p>On {@link #loadSkills()} the registry:
 * <ol>
 *   <li>Registers built-in programmatic skills (EchoSkill, SystemTimeSkill).</li>
 *   <li>Loads Markdown skills from bundled, user-global, and project-local dirs,
 *       with higher-priority entries overriding lower-priority duplicates.</li>
 * </ol>
 */
public class SkillRegistry {

    private static final Logger log = LoggerFactory.getLogger(SkillRegistry.class);

    // Priority levels
    public static final int PRIORITY_BUNDLED  = 1;
    public static final int PRIORITY_USER     = 2;
    public static final int PRIORITY_PROJECT  = 3;

    private final OpenClawConfig config;

    /** Programmatic skills (Java code). */
    private final Map<String, Skill> programmaticSkills = new LinkedHashMap<>();

    /** Markdown-based skills; higher priority wins on name collision. */
    private final Map<String, LoadedSkill> markdownSkills = new LinkedHashMap<>();

    public SkillRegistry(OpenClawConfig config) {
        this.config = config;
    }

    // -------------------------------------------------------------------------
    // Loading
    // -------------------------------------------------------------------------

    /** Loads bundled programmatic skills and Markdown skills from all directories. */
    public void loadSkills() {
        // Built-in programmatic skills
        register(new EchoSkill());
        register(new SystemTimeSkill());

        // User-global Markdown skills
        Path userSkillsDir = Path.of(System.getProperty("user.home"), ".openclaw", "skills");
        addAll(SkillLoader.loadFrom(userSkillsDir, PRIORITY_USER));

        // Project-local Markdown skills
        Path projectSkillsDir = Path.of(".openclaw", "skills");
        addAll(SkillLoader.loadFrom(projectSkillsDir, PRIORITY_PROJECT));

        log.debug("Skill registry ready: {} programmatic, {} markdown",
            programmaticSkills.size(), markdownSkills.size());
    }

    // -------------------------------------------------------------------------
    // Registration
    // -------------------------------------------------------------------------

    /** Registers a programmatic skill. */
    public void register(Skill skill) {
        programmaticSkills.put(skill.getName(), skill);
        log.debug("Registered programmatic skill: {}", skill.getName());
    }

    /** Adds Markdown skills, respecting priority (higher wins). */
    public void addAll(List<LoadedSkill> skills) {
        for (LoadedSkill ls : skills) {
            LoadedSkill existing = markdownSkills.get(ls.meta().name());
            if (existing == null || ls.priority() > existing.priority()) {
                markdownSkills.put(ls.meta().name(), ls);
                log.debug("Registered markdown skill '{}' (priority {})",
                    ls.meta().name(), ls.priority());
            }
        }
    }

    /** Directly adds a single Markdown skill (convenience for tests). */
    public void add(LoadedSkill skill) {
        addAll(List.of(skill));
    }

    // -------------------------------------------------------------------------
    // Queries
    // -------------------------------------------------------------------------

    public Skill getSkill(String name) {
        return programmaticSkills.get(name);
    }

    public LoadedSkill getMarkdownSkill(String name) {
        return markdownSkills.get(name);
    }

    /** Returns the prompt snippets from all loaded Markdown skills (for system prompt). */
    public List<String> getSkillSnippets() {
        return markdownSkills.values().stream()
            .map(LoadedSkill::promptSnippet)
            .toList();
    }

    /** Returns metadata for all Markdown skills (for skills.list RPC). */
    public List<LoadedSkill> getAllMarkdownSkills() {
        return List.copyOf(markdownSkills.values());
    }

    public Collection<Skill> getAllSkills() {
        return Collections.unmodifiableCollection(programmaticSkills.values());
    }

    public int getSkillCount() {
        return programmaticSkills.size() + markdownSkills.size();
    }

    // -------------------------------------------------------------------------
    // Legacy invoke (kept for backwards compat)
    // -------------------------------------------------------------------------

    public boolean invokeSkill(String name, String input) {
        Skill skill = programmaticSkills.get(name);
        if (skill == null) {
            log.warn("Skill not found: {}", name);
            return false;
        }
        skill.execute(input);
        return true;
    }
}
