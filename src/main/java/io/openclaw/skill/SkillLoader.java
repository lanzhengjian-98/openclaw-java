package io.openclaw.skill;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Scans a directory for {@code *.md} skill files, parses them, applies
 * {@link SkillGate} filtering, and returns a list of {@link LoadedSkill}s.
 *
 * <p>Priority levels (higher = wins on name collision):
 * <ul>
 *   <li>1 — bundled classpath skills</li>
 *   <li>2 — user-global skills ({@code ~/.openclaw/skills/})</li>
 *   <li>3 — project-local skills ({@code .openclaw/skills/})</li>
 * </ul>
 */
public final class SkillLoader {

    private static final Logger log = LoggerFactory.getLogger(SkillLoader.class);

    private SkillLoader() {}

    /**
     * Loads all valid skill files from {@code dir} at the given {@code priority}.
     * Files that fail to parse or are blocked by {@link SkillGate} are skipped
     * with a warning.
     *
     * @param dir      directory to scan (does nothing if it does not exist)
     * @param priority the priority level assigned to every skill in this directory
     * @return loaded skills (may be empty)
     */
    public static List<LoadedSkill> loadFrom(Path dir, int priority) {
        List<LoadedSkill> result = new ArrayList<>();

        if (!Files.isDirectory(dir)) {
            log.debug("Skills directory does not exist, skipping: {}", dir);
            return result;
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.md")) {
            for (Path file : stream) {
                LoadedSkill skill = tryLoad(file, priority);
                if (skill != null) result.add(skill);
            }
        } catch (IOException e) {
            log.warn("Failed to scan skills directory {}: {}", dir, e.getMessage());
        }

        log.debug("Loaded {}/{} skill(s) from {}", result.size(), result.size(), dir);
        return result;
    }

    // -------------------------------------------------------------------------
    // Internal
    // -------------------------------------------------------------------------

    private static LoadedSkill tryLoad(Path file, int priority) {
        try {
            String content = Files.readString(file);
            SkillMeta meta = SkillParser.parse(content);

            if (!SkillGate.canLoad(meta)) {
                log.debug("Skill '{}' blocked by gate (bins/env/os)", meta.name());
                return null;
            }

            log.debug("Loaded skill '{}' from {}", meta.name(), file.getFileName());
            return new LoadedSkill(meta, priority, file);

        } catch (IllegalArgumentException e) {
            log.warn("Skipping malformed skill file {}: {}", file.getFileName(), e.getMessage());
            return null;
        } catch (IOException e) {
            log.warn("Failed to read skill file {}: {}", file.getFileName(), e.getMessage());
            return null;
        }
    }
}
