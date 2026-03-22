package io.openclaw.session;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Represents a single conversation session identified by a {@link SessionKey}.
 *
 * <p>State transitions are guarded by an internal lock and validated against
 * {@link SessionState#canTransitionTo(SessionState)}.
 */
public final class Session {

    private final SessionKey  key;
    private final Instant     createdAt;
    private volatile Instant  lastActiveAt;
    private final AtomicInteger turnCount = new AtomicInteger(0);

    private volatile SessionState state;
    private final ReentrantLock   stateLock = new ReentrantLock();

    // -------------------------------------------------------------------------
    // Construction
    // -------------------------------------------------------------------------

    public Session(SessionKey key) {
        this.key          = key;
        this.createdAt    = Instant.now();
        this.lastActiveAt = this.createdAt;
        this.state        = SessionState.CREATED;
    }

    // -------------------------------------------------------------------------
    // State transitions
    // -------------------------------------------------------------------------

    /**
     * Transitions to {@link SessionState#ACTIVE}.
     * Valid from: CREATED, RUNNING, COMPACTING.
     */
    public void activate() {
        transition(SessionState.ACTIVE);
        touch();
    }

    /**
     * Transitions to {@link SessionState#RUNNING}.
     * Valid from: ACTIVE.
     */
    public void startTurn() {
        transition(SessionState.RUNNING);
        touch();
    }

    /**
     * Transitions back to {@link SessionState#ACTIVE} and increments the turn counter.
     * Valid from: RUNNING.
     */
    public void endTurn() {
        transition(SessionState.ACTIVE);
        turnCount.incrementAndGet();
        touch();
    }

    /**
     * Transitions to {@link SessionState#COMPACTING}.
     * Valid from: ACTIVE or RUNNING.
     */
    public void startCompaction() {
        transition(SessionState.COMPACTING);
    }

    /**
     * Transitions from {@link SessionState#COMPACTING} back to {@link SessionState#ACTIVE}.
     */
    public void finishCompaction() {
        transition(SessionState.ACTIVE);
        touch();
    }

    /**
     * Permanently marks the session as {@link SessionState#EXPIRED}.
     * Can be called from any state.
     */
    public void expire() {
        stateLock.lock();
        try {
            if (state == SessionState.EXPIRED) return; // idempotent
            state = SessionState.EXPIRED;
        } finally {
            stateLock.unlock();
        }
    }

    // -------------------------------------------------------------------------
    // Accessors
    // -------------------------------------------------------------------------

    public SessionKey   getKey()          { return key; }
    public SessionState getState()        { return state; }
    public Instant      getCreatedAt()    { return createdAt; }
    public Instant      getLastActiveAt() { return lastActiveAt; }
    public int          getTurnCount()    { return turnCount.get(); }

    public boolean isExpired() { return state == SessionState.EXPIRED; }
    public boolean isActive()  { return state == SessionState.ACTIVE;  }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private void transition(SessionState next) {
        stateLock.lock();
        try {
            if (!state.canTransitionTo(next)) {
                throw new IllegalStateException(
                    "Invalid session state transition: " + state + " → " + next
                    + " [key=" + key.toKeyString() + "]");
            }
            state = next;
        } finally {
            stateLock.unlock();
        }
    }

    private void touch() {
        lastActiveAt = Instant.now();
    }

    // -------------------------------------------------------------------------
    // Object overrides
    // -------------------------------------------------------------------------

    @Override
    public String toString() {
        return "Session{key='%s', state=%s, turns=%d}".formatted(
            key.toKeyString(), state, turnCount.get());
    }
}
