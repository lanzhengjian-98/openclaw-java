package io.openclaw.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

/**
 * JSON message exchanged over the Gateway WebSocket.
 *
 * <pre>
 * {
 *   "type":    "chat" | "skill.invoke" | "session.info" | "ping" | ...,
 *   "content": "message text or payload",
 *   "meta":    { optional key-value metadata }
 * }
 * </pre>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GatewayMessage(
    String type,
    String content,
    Map<String, Object> meta
) {
    public GatewayMessage {
        if (type == null) type = "unknown";
        if (content == null) content = "";
    }
}
