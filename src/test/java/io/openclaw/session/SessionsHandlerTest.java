package io.openclaw.session;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.gateway.ClientConnection;
import io.openclaw.gateway.RpcHandler;
import io.openclaw.gateway.handlers.SessionsHandler;
import io.openclaw.protocol.FrameCodec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SessionsHandlerTest {

    private SessionManager   manager;
    private SessionsHandler  handler;

    @BeforeEach
    void setUp() {
        manager = new SessionManager();
        handler = new SessionsHandler(manager);
    }

    // -------------------------------------------------------------------------
    // sessions.create
    // -------------------------------------------------------------------------

    @Test
    void createReturnsSessionJson() throws Exception {
        JsonNode result = invoke(handler.create(), params("key", "agent:bot1:main"));
        assertEquals("agent:bot1:main", result.get("key").asText());
        assertEquals("MAIN",           result.get("scope").asText());
        assertEquals("ACTIVE",         result.get("state").asText());
    }

    @Test
    void createActivatesSession() throws Exception {
        invoke(handler.create(), params("key", "agent:bot1:main"));
        Session s = manager.get(SessionKey.main("bot1")).orElseThrow();
        assertEquals(SessionState.ACTIVE, s.getState());
    }

    @Test
    void createDuplicateThrowsAlreadyExists() {
        assertDoesNotThrow(() -> invoke(handler.create(), params("key", "agent:bot1:main")));
        RpcHandler.RpcException ex = assertThrows(RpcHandler.RpcException.class,
            () -> invoke(handler.create(), params("key", "agent:bot1:main")));
        assertEquals("ALREADY_EXISTS", ex.getCode());
    }

    @Test
    void createMissingKeyThrowsInvalidParams() {
        RpcHandler.RpcException ex = assertThrows(RpcHandler.RpcException.class,
            () -> invoke(handler.create(), FrameCodec.mapper().createObjectNode()));
        assertEquals("INVALID_PARAMS", ex.getCode());
    }

    @Test
    void createInvalidKeyFormatThrowsInvalidParams() {
        RpcHandler.RpcException ex = assertThrows(RpcHandler.RpcException.class,
            () -> invoke(handler.create(), params("key", "bad-key-format")));
        assertEquals("INVALID_PARAMS", ex.getCode());
    }

    // -------------------------------------------------------------------------
    // sessions.get
    // -------------------------------------------------------------------------

    @Test
    void getExistingSession() throws Exception {
        invoke(handler.create(), params("key", "cron:daily"));
        JsonNode result = invoke(handler.get(), params("key", "cron:daily"));
        assertEquals("cron:daily", result.get("key").asText());
        assertEquals("CRON",       result.get("scope").asText());
    }

    @Test
    void getMissingSessionThrowsNotFound() {
        RpcHandler.RpcException ex = assertThrows(RpcHandler.RpcException.class,
            () -> invoke(handler.get(), params("key", "cron:missing")));
        assertEquals("NOT_FOUND", ex.getCode());
    }

    // -------------------------------------------------------------------------
    // sessions.list
    // -------------------------------------------------------------------------

    @Test
    void listAllSessions() throws Exception {
        invoke(handler.create(), params("key", "agent:bot1:main"));
        invoke(handler.create(), params("key", "cron:job-1"));

        JsonNode result = invoke(handler.list(), FrameCodec.mapper().createObjectNode());
        assertEquals(2, result.get("count").asInt());
        assertEquals(2, result.get("sessions").size());
    }

    @Test
    void listFiltersByScope() throws Exception {
        invoke(handler.create(), params("key", "agent:bot1:main"));
        invoke(handler.create(), params("key", "cron:job-1"));

        JsonNode result = invoke(handler.list(), params("scope", "CRON"));
        assertEquals(1, result.get("count").asInt());
        assertEquals("cron:job-1", result.get("sessions").get(0).get("key").asText());
    }

    @Test
    void listFiltersByAgentId() throws Exception {
        invoke(handler.create(), params("key", "agent:agentA:main"));
        invoke(handler.create(), params("key", "agent:agentB:main"));

        JsonNode result = invoke(handler.list(), params("agentId", "agentA"));
        assertEquals(1, result.get("count").asInt());
        assertEquals("agent:agentA:main", result.get("sessions").get(0).get("key").asText());
    }

    @Test
    void listEmptyReturnsZeroCount() throws Exception {
        JsonNode result = invoke(handler.list(), null);
        assertEquals(0, result.get("count").asInt());
    }

    // -------------------------------------------------------------------------
    // sessions.delete
    // -------------------------------------------------------------------------

    @Test
    void deleteExistingSession() throws Exception {
        invoke(handler.create(), params("key", "cron:job-del"));
        JsonNode result = invoke(handler.delete(), params("key", "cron:job-del"));
        assertEquals("cron:job-del", result.get("deleted").asText());
        assertEquals(0, manager.size());
    }

    @Test
    void deleteMissingSessionThrowsNotFound() {
        RpcHandler.RpcException ex = assertThrows(RpcHandler.RpcException.class,
            () -> invoke(handler.delete(), params("key", "cron:ghost")));
        assertEquals("NOT_FOUND", ex.getCode());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private JsonNode invoke(RpcHandler h, JsonNode params) throws Exception {
        Object result = h.handle(null, params);
        return FrameCodec.mapper().valueToTree(result);
    }

    private static ObjectNode params(String key, String value) {
        ObjectNode node = FrameCodec.mapper().createObjectNode();
        node.put(key, value);
        return node;
    }
}
