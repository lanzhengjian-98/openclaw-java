package io.openclaw.gateway.handlers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.gateway.ClientConnection;
import io.openclaw.gateway.RpcHandler;
import io.openclaw.protocol.FrameCodec;
import io.openclaw.session.Session;
import io.openclaw.session.SessionKey;
import io.openclaw.session.SessionManager;
import io.openclaw.session.SessionScope;

import java.util.Optional;

/**
 * RPC handlers for session management.
 *
 * <p>Register each method individually:
 * <pre>
 *   dispatcher.register("sessions.list",   new SessionsHandler(manager).list());
 *   dispatcher.register("sessions.get",    new SessionsHandler(manager).get());
 *   dispatcher.register("sessions.create", new SessionsHandler(manager).create());
 *   dispatcher.register("sessions.delete", new SessionsHandler(manager).delete());
 * </pre>
 */
public class SessionsHandler {

    private final SessionManager manager;

    public SessionsHandler(SessionManager manager) {
        this.manager = manager;
    }

    // -------------------------------------------------------------------------
    // sessions.list — params: { scope?: string, agentId?: string }
    // -------------------------------------------------------------------------

    public RpcHandler list() {
        return (conn, params) -> {
            String scopeFilter   = textOrNull(params, "scope");
            String agentIdFilter = textOrNull(params, "agentId");

            var sessions = manager.listAll().stream()
                .filter(s -> scopeFilter   == null || s.getKey().getScope().name().equalsIgnoreCase(scopeFilter))
                .filter(s -> agentIdFilter == null || agentIdFilter.equals(s.getKey().getAgentId()))
                .map(this::toJson)
                .toList();

            ObjectNode result = FrameCodec.mapper().createObjectNode();
            ArrayNode  array  = result.putArray("sessions");
            sessions.forEach(array::add);
            result.put("count", sessions.size());
            return result;
        };
    }

    // -------------------------------------------------------------------------
    // sessions.get — params: { key: string }
    // -------------------------------------------------------------------------

    public RpcHandler get() {
        return (conn, params) -> {
            String rawKey = requireText(params, "key");
            SessionKey key = parseKey(rawKey);

            Optional<Session> session = manager.get(key);
            if (session.isEmpty()) {
                throw new RpcHandler.RpcException("NOT_FOUND", "Session not found: " + rawKey);
            }
            return toJson(session.get());
        };
    }

    // -------------------------------------------------------------------------
    // sessions.create — params: { key: string }
    // -------------------------------------------------------------------------

    public RpcHandler create() {
        return (conn, params) -> {
            String rawKey = requireText(params, "key");
            SessionKey key = parseKey(rawKey);

            if (manager.get(key).isPresent()) {
                throw new RpcHandler.RpcException("ALREADY_EXISTS", "Session already exists: " + rawKey);
            }

            Session session = manager.getOrCreate(key);
            session.activate();
            return toJson(session);
        };
    }

    // -------------------------------------------------------------------------
    // sessions.delete — params: { key: string }
    // -------------------------------------------------------------------------

    public RpcHandler delete() {
        return (conn, params) -> {
            String rawKey = requireText(params, "key");
            SessionKey key = parseKey(rawKey);

            if (manager.get(key).isEmpty()) {
                throw new RpcHandler.RpcException("NOT_FOUND", "Session not found: " + rawKey);
            }

            manager.destroy(key);

            ObjectNode result = FrameCodec.mapper().createObjectNode();
            result.put("deleted", rawKey);
            return result;
        };
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private ObjectNode toJson(Session s) {
        ObjectNode node = FrameCodec.mapper().createObjectNode();
        node.put("key",          s.getKey().toKeyString());
        node.put("scope",        s.getKey().getScope().name());
        node.put("state",        s.getState().name());
        node.put("turnCount",    s.getTurnCount());
        node.put("createdAt",    s.getCreatedAt().toString());
        node.put("lastActiveAt", s.getLastActiveAt().toString());
        if (s.getKey().getAgentId() != null) {
            node.put("agentId", s.getKey().getAgentId());
        }
        return node;
    }

    private static SessionKey parseKey(String rawKey) throws RpcHandler.RpcException {
        try {
            return SessionKey.parse(rawKey);
        } catch (IllegalArgumentException e) {
            throw new RpcHandler.RpcException("INVALID_PARAMS", "Invalid session key: " + e.getMessage());
        }
    }

    private static String requireText(JsonNode params, String field) throws RpcHandler.RpcException {
        if (params == null || !params.hasNonNull(field) || params.get(field).asText().isBlank()) {
            throw new RpcHandler.RpcException("INVALID_PARAMS", "Missing required field: " + field);
        }
        return params.get(field).asText();
    }

    private static String textOrNull(JsonNode params, String field) {
        if (params == null || !params.hasNonNull(field)) return null;
        String v = params.get(field).asText();
        return v.isBlank() ? null : v;
    }
}
