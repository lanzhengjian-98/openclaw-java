package io.openclaw.gateway;

import io.openclaw.protocol.FrameCodec;
import io.openclaw.protocol.frame.RequestFrame;
import io.openclaw.protocol.frame.ResponseFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Routes incoming {@link RequestFrame}s to registered {@link RpcHandler}s.
 *
 * <p>Features:
 * <ul>
 *   <li><b>Registration</b> — {@link #register(String, RpcHandler)}</li>
 *   <li><b>Auth guard</b> — unauthenticated connections may only call {@code connect}</li>
 *   <li><b>Idempotency cache</b> — duplicate request IDs replay the cached response
 *       (LRU, last 1 000 entries)</li>
 * </ul>
 */
public class RpcDispatcher {

    private static final Logger log = LoggerFactory.getLogger(RpcDispatcher.class);

    private static final int IDEMPOTENCY_CACHE_SIZE = 1_000;

    /** Handler registry: method name → handler. */
    private final Map<String, RpcHandler> handlers = new LinkedHashMap<>();

    /**
     * LRU idempotency cache: request id → cached response.
     * Synchronised because multiple WebSocket worker threads may call dispatch concurrently.
     */
    private final Map<String, ResponseFrame> idempotencyCache =
            Collections.synchronizedMap(new LinkedHashMap<>(IDEMPOTENCY_CACHE_SIZE, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, ResponseFrame> eldest) {
                    return size() > IDEMPOTENCY_CACHE_SIZE;
                }
            });

    // -------------------------------------------------------------------------
    // Registration
    // -------------------------------------------------------------------------

    /** Register a handler for the given RPC method name. */
    public void register(String method, RpcHandler handler) {
        handlers.put(method, handler);
        log.debug("Registered RPC handler: {}", method);
    }

    // -------------------------------------------------------------------------
    // Dispatch
    // -------------------------------------------------------------------------

    /**
     * Dispatch a request frame to its handler and return the response.
     *
     * <p>Returns {@code UNAUTHORIZED} if the connection is not authenticated and
     * the method is not {@code connect}. Returns {@code METHOD_NOT_FOUND} if no
     * handler is registered. Exceptions from handlers are converted to error responses.
     */
    public ResponseFrame dispatch(ClientConnection conn, RequestFrame req) {
        String method = req.getMethod();

        if (method == null || method.isBlank()) {
            return FrameCodec.errorResponse(req.getId(), "INVALID_REQUEST", "Method must not be blank");
        }

        // Auth guard: only "connect" is permitted before authentication
        if (!conn.isAuthenticated() && !"connect".equals(method)) {
            log.debug("Unauthenticated call to '{}' from {}", method, conn.remoteAddress());
            return FrameCodec.errorResponse(req.getId(), "UNAUTHORIZED",
                    "Not authenticated — call connect first");
        }

        // Idempotency: replay cached response for duplicate request ids
        String requestId = req.getId();
        if (requestId != null) {
            ResponseFrame cached = idempotencyCache.get(requestId);
            if (cached != null) {
                log.debug("Replaying cached response for id={}", requestId);
                return cached;
            }
        }

        RpcHandler handler = handlers.get(method);
        if (handler == null) {
            log.debug("No handler for method '{}', returning METHOD_NOT_FOUND", method);
            return cache(requestId,
                    FrameCodec.errorResponse(requestId, "METHOD_NOT_FOUND", "Unknown method: " + method));
        }

        try {
            Object result = handler.handle(conn, req.getParams());
            return cache(requestId, FrameCodec.okResponse(requestId, result));
        } catch (RpcHandler.RpcException e) {
            log.debug("RPC error in '{}': {} — {}", method, e.getCode(), e.getMessage());
            // Do NOT cache auth/validation errors — they should be retriable
            return FrameCodec.errorResponse(requestId, e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error in handler for '{}': {}", method, e.getMessage(), e);
            return FrameCodec.errorResponse(requestId, "INTERNAL_ERROR", "Internal server error");
        }
    }

    // -------------------------------------------------------------------------
    // Internals
    // -------------------------------------------------------------------------

    private ResponseFrame cache(String requestId, ResponseFrame response) {
        if (requestId != null) {
            idempotencyCache.put(requestId, response);
        }
        return response;
    }
}
