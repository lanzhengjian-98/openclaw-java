package io.openclaw.gateway.handlers;

import com.fasterxml.jackson.databind.JsonNode;
import io.openclaw.agent.AgentContext;
import io.openclaw.agent.AgentEventListener;
import io.openclaw.agent.AgentRuntime;
import io.openclaw.gateway.ClientConnection;
import io.openclaw.gateway.RpcHandler;
import io.openclaw.protocol.FrameCodec;
import io.openclaw.session.SessionKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * RPC handler for {@code agent.send}.
 *
 * <p>Accepts:
 * <pre>
 * {
 *   "sessionKey": "agent:main-agent:main",
 *   "message":    "Hello, what can you do?"
 * }
 * </pre>
 *
 * <p>Returns {@code { "queued": true }} immediately; the turn runs in a
 * virtual thread and pushes results back via {@link AgentEventListener} events.
 */
public class AgentSendHandler implements RpcHandler {

    private static final Logger log = LoggerFactory.getLogger(AgentSendHandler.class);

    private final AgentRuntime      runtime;
    private final AgentContext      defaultContext;
    private final AgentEventListener eventListener;

    /**
     * @param runtime        the runtime to execute turns on
     * @param defaultContext base context (system prompt, tools, etc.)
     * @param eventListener  receives all {@link io.openclaw.agent.AgentEvent}s
     *                       emitted during the turn
     */
    public AgentSendHandler(AgentRuntime runtime,
                            AgentContext defaultContext,
                            AgentEventListener eventListener) {
        this.runtime       = runtime;
        this.defaultContext = defaultContext;
        this.eventListener = eventListener;
    }

    @Override
    public Object handle(ClientConnection conn, JsonNode params) throws RpcException {
        String rawKey = requireText(params, "sessionKey");
        String message = requireText(params, "message");

        SessionKey key;
        try {
            key = SessionKey.parse(rawKey);
        } catch (IllegalArgumentException e) {
            throw new RpcException("INVALID_PARAMS", "Invalid sessionKey: " + e.getMessage());
        }

        // Fire and forget — virtual thread so the RPC response returns immediately
        Thread.ofVirtual()
            .name("agent-turn-" + rawKey)
            .start(() -> {
                try {
                    runtime.runTurn(key, message, defaultContext, eventListener);
                } catch (Exception e) {
                    log.error("Unhandled error in agent turn for {}", rawKey, e);
                }
            });

        return Map.of("queued", true, "sessionKey", rawKey);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static String requireText(JsonNode params, String field) throws RpcException {
        if (params == null || !params.hasNonNull(field) || params.get(field).asText().isBlank()) {
            throw new RpcException("INVALID_PARAMS", "Missing required field: " + field);
        }
        return params.get(field).asText();
    }
}
