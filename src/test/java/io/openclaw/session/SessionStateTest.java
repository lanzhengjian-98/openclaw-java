package io.openclaw.session;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SessionStateTest {

    @Test
    void createdCanActivate() {
        Session s = newMain();
        s.activate();
        assertEquals(SessionState.ACTIVE, s.getState());
    }

    @Test
    void activeCanStartTurn() {
        Session s = newMain();
        s.activate();
        s.startTurn();
        assertEquals(SessionState.RUNNING, s.getState());
    }

    @Test
    void runningCanEndTurn() {
        Session s = newMain();
        s.activate();
        s.startTurn();
        s.endTurn();
        assertEquals(SessionState.ACTIVE, s.getState());
        assertEquals(1, s.getTurnCount());
    }

    @Test
    void activeCanStartCompaction() {
        Session s = newMain();
        s.activate();
        s.startCompaction();
        assertEquals(SessionState.COMPACTING, s.getState());
    }

    @Test
    void runningCanStartCompaction() {
        Session s = newMain();
        s.activate();
        s.startTurn();
        s.startCompaction();
        assertEquals(SessionState.COMPACTING, s.getState());
    }

    @Test
    void compactingCanFinish() {
        Session s = newMain();
        s.activate();
        s.startCompaction();
        s.finishCompaction();
        assertEquals(SessionState.ACTIVE, s.getState());
    }

    @Test
    void anyStateCanExpire() {
        Session s1 = newMain();
        s1.expire();
        assertTrue(s1.isExpired());

        Session s2 = newMain();
        s2.activate();
        s2.expire();
        assertTrue(s2.isExpired());

        Session s3 = newMain();
        s3.activate();
        s3.startTurn();
        s3.expire();
        assertTrue(s3.isExpired());
    }

    @Test
    void expireIsIdempotent() {
        Session s = newMain();
        s.expire();
        assertDoesNotThrow(s::expire);
        assertTrue(s.isExpired());
    }

    @Test
    void expiredSessionCannotTransition() {
        Session s = newMain();
        s.expire();
        assertThrows(IllegalStateException.class, s::activate);
    }

    @Test
    void invalidTransitionThrows() {
        // CREATED → RUNNING is not allowed
        Session s = newMain();
        assertThrows(IllegalStateException.class, s::startTurn);
    }

    @Test
    void multipleTurnsIncrementCounter() {
        Session s = newMain();
        s.activate();
        for (int i = 0; i < 5; i++) {
            s.startTurn();
            s.endTurn();
        }
        assertEquals(5, s.getTurnCount());
    }

    @Test
    void lastActiveAtUpdatesOnActivate() throws InterruptedException {
        Session s = newMain();
        var before = s.getLastActiveAt();
        Thread.sleep(5);
        s.activate();
        assertTrue(s.getLastActiveAt().isAfter(before));
    }

    private static Session newMain() {
        return new Session(SessionKey.main("test-agent"));
    }
}
