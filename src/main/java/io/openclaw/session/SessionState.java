package io.openclaw.session;

/**
 * Lifecycle states of a {@link Session}.
 *
 * <pre>
 *   CREATED ──► ACTIVE ◄──► RUNNING
 *                  │              │
 *                  └──► COMPACTING ◄─┘
 *                            │
 *                            ▼
 *                         EXPIRED  (also reachable from any state via expire())
 * </pre>
 */
public enum SessionState {

    /** Freshly allocated; no history loaded yet. */
    CREATED,

    /** History loaded and ready to accept a new turn. */
    ACTIVE,

    /** An agent turn is currently executing. */
    RUNNING,

    /** History is being compacted (summarised) in the background. */
    COMPACTING,

    /** Session has been permanently closed and must not be used. */
    EXPIRED;

    // -------------------------------------------------------------------------
    // Transition guards
    // -------------------------------------------------------------------------

    /** Returns {@code true} if a transition to {@code next} is allowed. */
    public boolean canTransitionTo(SessionState next) {
        return switch (this) {
            case CREATED    -> next == ACTIVE    || next == EXPIRED;
            case ACTIVE     -> next == RUNNING   || next == COMPACTING || next == EXPIRED;
            case RUNNING    -> next == ACTIVE    || next == COMPACTING || next == EXPIRED;
            case COMPACTING -> next == ACTIVE    || next == EXPIRED;
            case EXPIRED    -> false;
        };
    }
}
