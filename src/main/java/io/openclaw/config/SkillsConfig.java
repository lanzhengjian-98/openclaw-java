package io.openclaw.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuration for the Skills system.
 */
public class SkillsConfig {

    private LoadConfig load = new LoadConfig();

    /**
     * Bundled skill names that are permitted to load.
     * Empty list = all bundled skills are allowed.
     */
    private List<String> allowBundled = new ArrayList<>();

    public LoadConfig getLoad() { return load; }
    public void setLoad(LoadConfig load) { this.load = load; }

    public List<String> getAllowBundled() { return allowBundled; }
    public void setAllowBundled(List<String> allowBundled) { this.allowBundled = allowBundled; }

    /** File-watching settings for hot-reload of SKILL.md files. */
    public static class LoadConfig {
        private boolean watch = true;
        private int watchDebounceMs = 250;

        public boolean isWatch() { return watch; }
        public void setWatch(boolean watch) { this.watch = watch; }

        public int getWatchDebounceMs() { return watchDebounceMs; }
        public void setWatchDebounceMs(int watchDebounceMs) { this.watchDebounceMs = watchDebounceMs; }
    }
}
