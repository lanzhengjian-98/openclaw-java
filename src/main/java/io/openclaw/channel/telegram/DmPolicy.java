package io.openclaw.channel.telegram;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Controls which Telegram users are allowed to open a DM session with the bot.
 *
 * <p>Three pairing modes:
 * <ul>
 *   <li><b>OPEN</b> — any user may send messages; every new chat_id is auto-paired.</li>
 *   <li><b>ALLOWLIST</b> — only explicitly allowed Telegram user IDs are accepted.</li>
 *   <li><b>CLOSED</b> — no new DM sessions; all messages are silently ignored.</li>
 * </ul>
 */
public final class DmPolicy {

    public enum Mode { OPEN, ALLOWLIST, CLOSED }

    private final Mode mode;

    /** Non-null only when mode == ALLOWLIST. Thread-safe for runtime additions. */
    private final Set<Long> allowedUserIds;

    // -------------------------------------------------------------------------
    // Factory methods
    // -------------------------------------------------------------------------

    public static DmPolicy open() {
        return new DmPolicy(Mode.OPEN, Set.of());
    }

    public static DmPolicy closed() {
        return new DmPolicy(Mode.CLOSED, Set.of());
    }

    public static DmPolicy allowlist(Collection<Long> userIds) {
        return new DmPolicy(Mode.ALLOWLIST, userIds);
    }

    public static DmPolicy allowlist(long... userIds) {
        Set<Long> ids = new CopyOnWriteArraySet<>();
        for (long id : userIds) ids.add(id);
        return new DmPolicy(Mode.ALLOWLIST, ids);
    }

    // -------------------------------------------------------------------------
    // Constructor
    // -------------------------------------------------------------------------

    private DmPolicy(Mode mode, Collection<Long> userIds) {
        this.mode           = mode;
        this.allowedUserIds = new CopyOnWriteArraySet<>(userIds);
    }

    // -------------------------------------------------------------------------
    // Runtime management (ALLOWLIST only)
    // -------------------------------------------------------------------------

    /** Adds a user ID to the allowlist. No-op in OPEN/CLOSED mode. */
    public void allow(long userId) {
        allowedUserIds.add(userId);
    }

    /** Removes a user ID from the allowlist. No-op in OPEN/CLOSED mode. */
    public void revoke(long userId) {
        allowedUserIds.remove(userId);
    }

    // -------------------------------------------------------------------------
    // Policy check
    // -------------------------------------------------------------------------

    /**
     * Returns {@code true} if the given Telegram user is permitted to send messages.
     *
     * @param userId Telegram user ID (from {@code message.from.id})
     */
    public boolean isAllowed(long userId) {
        return switch (mode) {
            case OPEN      -> true;
            case CLOSED    -> false;
            case ALLOWLIST -> allowedUserIds.contains(userId);
        };
    }

    public Mode getMode() { return mode; }

    public Set<Long> getAllowedUserIds() { return Set.copyOf(allowedUserIds); }
}
