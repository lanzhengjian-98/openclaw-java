package io.openclaw.session;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SessionManagerTest {

    private SessionManager manager;

    @BeforeEach
    void setUp() {
        manager = new SessionManager();
    }

    // -------------------------------------------------------------------------
    // getOrCreate
    // -------------------------------------------------------------------------

    @Test
    void getOrCreateReturnsNewSession() {
        SessionKey key = SessionKey.main("agent-1");
        Session s = manager.getOrCreate(key);
        assertEquals(SessionState.CREATED, s.getState());
        assertEquals(key, s.getKey());
    }

    @Test
    void getOrCreateReturnsSameInstance() {
        SessionKey key = SessionKey.main("agent-1");
        Session s1 = manager.getOrCreate(key);
        Session s2 = manager.getOrCreate(key);
        assertSame(s1, s2);
    }

    @Test
    void differentKeysProduceDifferentSessions() {
        Session s1 = manager.getOrCreate(SessionKey.main("agent-1"));
        Session s2 = manager.getOrCreate(SessionKey.main("agent-2"));
        assertNotSame(s1, s2);
    }

    // -------------------------------------------------------------------------
    // get / getByRawKey
    // -------------------------------------------------------------------------

    @Test
    void getReturnsEmptyForUnknownKey() {
        Optional<Session> result = manager.get(SessionKey.main("nobody"));
        assertTrue(result.isEmpty());
    }

    @Test
    void getReturnsPresentAfterCreate() {
        SessionKey key = SessionKey.cron("job-1");
        manager.getOrCreate(key);
        assertTrue(manager.get(key).isPresent());
    }

    @Test
    void getByRawKeyWorks() {
        SessionKey key = SessionKey.dm("bot", "tg", "user1");
        manager.getOrCreate(key);
        assertTrue(manager.getByRawKey(key.toKeyString()).isPresent());
    }

    // -------------------------------------------------------------------------
    // destroy
    // -------------------------------------------------------------------------

    @Test
    void destroyExpiresSesssionAndRemovesIt() {
        SessionKey key = SessionKey.main("agent-1");
        Session s = manager.getOrCreate(key);

        manager.destroy(key);

        assertTrue(s.isExpired());
        assertTrue(manager.get(key).isEmpty());
        assertEquals(0, manager.size());
    }

    @Test
    void destroyOnNonExistentKeyIsNoOp() {
        assertDoesNotThrow(() -> manager.destroy(SessionKey.main("ghost")));
    }

    // -------------------------------------------------------------------------
    // listAll / listByScope / listByAgent
    // -------------------------------------------------------------------------

    @Test
    void listAllReturnsAllSessions() {
        manager.getOrCreate(SessionKey.main("a1"));
        manager.getOrCreate(SessionKey.main("a2"));
        manager.getOrCreate(SessionKey.cron("job-1"));
        assertEquals(3, manager.listAll().size());
    }

    @Test
    void listByScopeFiltersCorrectly() {
        manager.getOrCreate(SessionKey.main("a1"));
        manager.getOrCreate(SessionKey.main("a2"));
        manager.getOrCreate(SessionKey.cron("job-1"));

        List<Session> cronSessions = manager.listByScope(SessionScope.CRON);
        assertEquals(1, cronSessions.size());
        assertEquals(SessionScope.CRON, cronSessions.get(0).getKey().getScope());
    }

    @Test
    void listByAgentFiltersCorrectly() {
        manager.getOrCreate(SessionKey.main("agentX"));
        manager.getOrCreate(SessionKey.dm("agentX", "tg", "user1"));
        manager.getOrCreate(SessionKey.main("agentY"));

        List<Session> agentXSessions = manager.listByAgent("agentX");
        assertEquals(2, agentXSessions.size());
        assertTrue(agentXSessions.stream().allMatch(s -> "agentX".equals(s.getKey().getAgentId())));
    }

    @Test
    void sizeReflectsCurrentCount() {
        assertEquals(0, manager.size());
        manager.getOrCreate(SessionKey.main("a1"));
        assertEquals(1, manager.size());
        manager.destroy(SessionKey.main("a1"));
        assertEquals(0, manager.size());
    }
}
