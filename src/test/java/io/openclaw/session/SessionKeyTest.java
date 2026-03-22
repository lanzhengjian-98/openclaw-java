package io.openclaw.session;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class SessionKeyTest {

    // -------------------------------------------------------------------------
    // MAIN
    // -------------------------------------------------------------------------

    @Test
    void parseMain() {
        SessionKey k = SessionKey.parse("agent:myAgent:main");
        assertEquals(SessionScope.MAIN, k.getScope());
        assertEquals("myAgent", k.getAgentId());
        assertNull(k.getChannel());
        assertNull(k.getTargetId());
    }

    @Test
    void roundTripMain() {
        String raw = "agent:agent-01:main";
        assertEquals(raw, SessionKey.parse(raw).toKeyString());
    }

    @Test
    void factoryMain() {
        SessionKey k = SessionKey.main("agent-42");
        assertEquals(SessionScope.MAIN, k.getScope());
        assertEquals("agent:agent-42:main", k.toKeyString());
    }

    // -------------------------------------------------------------------------
    // DM
    // -------------------------------------------------------------------------

    @Test
    void parseDm() {
        SessionKey k = SessionKey.parse("agent:bot1:telegram:dm:user999");
        assertEquals(SessionScope.DM, k.getScope());
        assertEquals("bot1", k.getAgentId());
        assertEquals("telegram", k.getChannel());
        assertEquals("user999", k.getTargetId());
    }

    @Test
    void roundTripDm() {
        String raw = "agent:bot1:telegram:dm:user999";
        assertEquals(raw, SessionKey.parse(raw).toKeyString());
    }

    @Test
    void factoryDm() {
        SessionKey k = SessionKey.dm("bot1", "telegram", "user999");
        assertEquals(SessionScope.DM, k.getScope());
        assertEquals("agent:bot1:telegram:dm:user999", k.toKeyString());
    }

    // -------------------------------------------------------------------------
    // GROUP
    // -------------------------------------------------------------------------

    @Test
    void parseGroup() {
        SessionKey k = SessionKey.parse("agent:bot2:telegram:group:grp-1234");
        assertEquals(SessionScope.GROUP, k.getScope());
        assertEquals("bot2", k.getAgentId());
        assertEquals("telegram", k.getChannel());
        assertEquals("grp-1234", k.getTargetId());
    }

    @Test
    void roundTripGroup() {
        String raw = "agent:bot2:telegram:group:grp-1234";
        assertEquals(raw, SessionKey.parse(raw).toKeyString());
    }

    @Test
    void factoryGroup() {
        SessionKey k = SessionKey.group("bot2", "telegram", "grp-1234");
        assertEquals(SessionScope.GROUP, k.getScope());
        assertEquals("agent:bot2:telegram:group:grp-1234", k.toKeyString());
    }

    // -------------------------------------------------------------------------
    // CHANNEL
    // -------------------------------------------------------------------------

    @Test
    void parseChannel() {
        SessionKey k = SessionKey.parse("agent:bot3:slack:channel:C0123456");
        assertEquals(SessionScope.CHANNEL, k.getScope());
        assertEquals("bot3", k.getAgentId());
        assertEquals("slack", k.getChannel());
        assertEquals("C0123456", k.getTargetId());
    }

    @Test
    void roundTripChannel() {
        String raw = "agent:bot3:slack:channel:C0123456";
        assertEquals(raw, SessionKey.parse(raw).toKeyString());
    }

    @Test
    void factoryChannel() {
        SessionKey k = SessionKey.channel("bot3", "slack", "C0123456");
        assertEquals(SessionScope.CHANNEL, k.getScope());
        assertEquals("agent:bot3:slack:channel:C0123456", k.toKeyString());
    }

    // -------------------------------------------------------------------------
    // CRON
    // -------------------------------------------------------------------------

    @Test
    void parseCron() {
        SessionKey k = SessionKey.parse("cron:daily-report");
        assertEquals(SessionScope.CRON, k.getScope());
        assertNull(k.getAgentId());
        assertNull(k.getChannel());
        assertEquals("daily-report", k.getTargetId());
    }

    @Test
    void roundTripCron() {
        String raw = "cron:daily-report";
        assertEquals(raw, SessionKey.parse(raw).toKeyString());
    }

    @Test
    void factoryCron() {
        SessionKey k = SessionKey.cron("daily-report");
        assertEquals(SessionScope.CRON, k.getScope());
        assertEquals("cron:daily-report", k.toKeyString());
    }

    // -------------------------------------------------------------------------
    // Equality and hashCode
    // -------------------------------------------------------------------------

    @Test
    void equalKeysAreEqual() {
        SessionKey a = SessionKey.parse("agent:bot1:telegram:dm:user999");
        SessionKey b = SessionKey.dm("bot1", "telegram", "user999");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void differentKeysAreNotEqual() {
        assertNotEquals(
            SessionKey.parse("agent:bot1:telegram:dm:user1"),
            SessionKey.parse("agent:bot1:telegram:dm:user2")
        );
    }

    @Test
    void differentScopesAreNotEqual() {
        // DM vs GROUP with same "targetId" segment happen to differ by scope
        SessionKey dm    = SessionKey.parse("agent:bot:ch:dm:x");
        SessionKey group = SessionKey.parse("agent:bot:ch:group:x");
        assertNotEquals(dm, group);
    }

    // -------------------------------------------------------------------------
    // toString delegates to toKeyString
    // -------------------------------------------------------------------------

    @Test
    void toStringMatchesToKeyString() {
        SessionKey k = SessionKey.main("agent-01");
        assertEquals(k.toKeyString(), k.toString());
    }

    // -------------------------------------------------------------------------
    // Invalid input
    // -------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
        "",                        // blank
        "agent:",                  // missing agentId and rest
        "agent:bot",               // missing colon after agentId
        "agent:bot:",              // missing scope segment
        "agent::main",             // blank agentId
        "agent:bot::dm:peer",      // blank channel
        "agent:bot:ch:dm:",        // blank peerId
        "agent:bot:ch:group:",     // blank groupId
        "agent:bot:ch:channel:",   // blank channelId
        "cron:",                   // blank jobId
        "unknown:something",       // unknown prefix
        "agent:bot:ch:unknown:x",  // unknown scope keyword
    })
    void invalidKeyThrows(String key) {
        assertThrows(IllegalArgumentException.class, () -> SessionKey.parse(key));
    }

    @Test
    void nullKeyThrows() {
        assertThrows(IllegalArgumentException.class, () -> SessionKey.parse(null));
    }

    // -------------------------------------------------------------------------
    // Factory blank-argument guards
    // -------------------------------------------------------------------------

    @Test
    void mainFactoryBlankAgentIdThrows() {
        assertThrows(IllegalArgumentException.class, () -> SessionKey.main(""));
    }

    @Test
    void dmFactoryBlankPeerIdThrows() {
        assertThrows(IllegalArgumentException.class, () -> SessionKey.dm("bot", "ch", ""));
    }

    @Test
    void cronFactoryBlankJobIdThrows() {
        assertThrows(IllegalArgumentException.class, () -> SessionKey.cron(""));
    }
}
