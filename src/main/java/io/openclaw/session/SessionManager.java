package io.openclaw.session;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Creates, retrieves, and destroys {@link Session} objects keyed by {@link SessionKey}.
 *
 * <p>Thread-safe: backed by a {@link ConcurrentHashMap}. Individual session state
 * transitions are serialised inside {@link Session} itself.
 */
public class SessionManager {

    private static final Logger log = LoggerFactory.getLogger(SessionManager.class);

    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();

    // -------------------------------------------------------------------------
    // Core API
    // -------------------------------------------------------------------------

    /**
     * Returns the existing session for {@code key}, or creates a new one (in CREATED state).
     *
     * <p>The caller is responsible for calling {@link Session#activate()} before use.
     */
    public Session getOrCreate(SessionKey key) {
        String raw = key.toKeyString();
        return sessions.computeIfAbsent(raw, k -> {
            Session s = new Session(key);
            log.debug("Created session: {}", s);
            return s;
        });
    }

    /**
     * Returns an existing session, or {@link Optional#empty()} if not found.
     */
    public Optional<Session> get(SessionKey key) {
        return Optional.ofNullable(sessions.get(key.toKeyString()));
    }

    /**
     * Returns an existing session by raw key string, or {@link Optional#empty()}.
     */
    public Optional<Session> getByRawKey(String rawKey) {
        return Optional.ofNullable(sessions.get(rawKey));
    }

    /**
     * Expires and removes a session. No-op if the session does not exist.
     */
    public void destroy(SessionKey key) {
        Session removed = sessions.remove(key.toKeyString());
        if (removed != null) {
            removed.expire();
            log.debug("Destroyed session: {}", removed);
        }
    }

    /**
     * Returns all live (non-expired) sessions as an unmodifiable snapshot.
     */
    public Collection<Session> listAll() {
        return Collections.unmodifiableCollection(sessions.values());
    }

    /**
     * Returns all sessions whose key belongs to {@code scope}.
     */
    public List<Session> listByScope(SessionScope scope) {
        return sessions.values().stream()
            .filter(s -> s.getKey().getScope() == scope)
            .toList();
    }

    /**
     * Returns all sessions for a given agent ID.
     */
    public List<Session> listByAgent(String agentId) {
        return sessions.values().stream()
            .filter(s -> agentId.equals(s.getKey().getAgentId()))
            .toList();
    }

    /** Current number of tracked sessions. */
    public int size() {
        return sessions.size();
    }
}
