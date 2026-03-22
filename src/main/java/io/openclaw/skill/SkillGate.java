package io.openclaw.skill;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;

/**
 * Determines whether a skill can be loaded on the current host by checking:
 * <ul>
 *   <li><b>bins</b> — required executables must exist on {@code PATH}</li>
 *   <li><b>env</b>  — required environment variables must be non-blank</li>
 *   <li><b>os</b>   — current OS must match one of the listed names</li>
 * </ul>
 *
 * <p>An empty list for any gate means "no restriction".
 */
public final class SkillGate {

    private static final Logger log = LoggerFactory.getLogger(SkillGate.class);

    private SkillGate() {}

    /**
     * Returns {@code true} if all gate conditions for {@code meta} are satisfied.
     */
    public static boolean canLoad(SkillMeta meta) {
        return checkOs(meta.os())
            && checkEnv(meta.env())
            && checkBins(meta.bins());
    }

    // -------------------------------------------------------------------------
    // OS gate
    // -------------------------------------------------------------------------

    static boolean checkOs(List<String> allowed) {
        if (allowed.isEmpty()) return true;
        String current = currentOs();
        boolean ok = allowed.stream().anyMatch(o -> current.contains(o.toLowerCase()));
        if (!ok) log.debug("OS gate failed: current={}, required={}", current, allowed);
        return ok;
    }

    static String currentOs() {
        String name = System.getProperty("os.name", "").toLowerCase();
        if (name.contains("win"))   return "windows";
        if (name.contains("mac"))   return "macos";
        if (name.contains("linux")) return "linux";
        return name;
    }

    // -------------------------------------------------------------------------
    // Env gate
    // -------------------------------------------------------------------------

    static boolean checkEnv(List<String> required) {
        for (String var : required) {
            String value = System.getenv(var);
            if (value == null || value.isBlank()) {
                log.debug("Env gate failed: {} is not set", var);
                return false;
            }
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Bins gate
    // -------------------------------------------------------------------------

    static boolean checkBins(List<String> bins) {
        for (String bin : bins) {
            if (!isBinAvailable(bin)) {
                log.debug("Bin gate failed: {} not found on PATH", bin);
                return false;
            }
        }
        return true;
    }

    static boolean isBinAvailable(String bin) {
        String[] cmd = isWindows()
            ? new String[]{"where", bin}
            : new String[]{"which", bin};
        try {
            Process p = new ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .start();
            return p.waitFor() == 0;
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
