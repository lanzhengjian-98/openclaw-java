package io.openclaw.channel.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages the lifecycle of {@link TelegramChannel} instances.
 *
 * <p>Each channel is keyed by a logical name (e.g. {@code "default"}, {@code "support"}).
 * Channels can be registered, started, stopped, and removed at runtime.
 *
 * <p>Thread-safe.
 */
public class ChannelRegistry {

    private static final Logger log = LoggerFactory.getLogger(ChannelRegistry.class);

    private final Map<String, TelegramChannel> channels = new ConcurrentHashMap<>();

    // -------------------------------------------------------------------------
    // Registration
    // -------------------------------------------------------------------------

    /**
     * Registers a channel under {@code name}. If a channel with the same name
     * already exists it is stopped and replaced.
     */
    public void register(String name, TelegramChannel channel) {
        TelegramChannel old = channels.put(name, channel);
        if (old != null && old.isRunning()) {
            log.info("Stopping replaced channel '{}'", name);
            old.stop();
        }
        log.info("Registered channel '{}'", name);
    }

    /**
     * Removes and stops the channel registered under {@code name}.
     *
     * @return {@code true} if a channel was found and removed
     */
    public boolean remove(String name) {
        TelegramChannel ch = channels.remove(name);
        if (ch == null) return false;
        if (ch.isRunning()) ch.stop();
        log.info("Removed channel '{}'", name);
        return true;
    }

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    /**
     * Starts the named channel. No-op if already running or not found.
     */
    public void start(String name) {
        TelegramChannel ch = channels.get(name);
        if (ch == null) {
            log.warn("start(): channel '{}' not found", name);
            return;
        }
        ch.start();
    }

    /**
     * Stops the named channel. No-op if not running or not found.
     */
    public void stop(String name) {
        TelegramChannel ch = channels.get(name);
        if (ch == null) {
            log.warn("stop(): channel '{}' not found", name);
            return;
        }
        ch.stop();
    }

    /** Starts all registered channels. */
    public void startAll() {
        channels.forEach((name, ch) -> {
            if (!ch.isRunning()) ch.start();
        });
    }

    /** Stops all registered channels. */
    public void stopAll() {
        channels.forEach((name, ch) -> {
            if (ch.isRunning()) ch.stop();
        });
        log.info("All channels stopped");
    }

    // -------------------------------------------------------------------------
    // Accessors
    // -------------------------------------------------------------------------

    public TelegramChannel get(String name) {
        return channels.get(name);
    }

    public boolean contains(String name) {
        return channels.containsKey(name);
    }

    public Collection<String> names() {
        return Collections.unmodifiableSet(channels.keySet());
    }

    public int size() {
        return channels.size();
    }
}
