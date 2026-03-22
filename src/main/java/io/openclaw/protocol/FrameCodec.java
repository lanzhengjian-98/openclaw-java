package io.openclaw.protocol;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.openclaw.protocol.frame.EventFrame;
import io.openclaw.protocol.frame.Frame;
import io.openclaw.protocol.frame.ResponseFrame;

/**
 * Serializes and deserializes {@link Frame} objects to/from JSON strings.
 *
 * <p>Usage:
 * <pre>{@code
 * Frame frame = FrameCodec.decode(rawJson);
 * String json  = FrameCodec.encode(frame);
 * }</pre>
 *
 * <p>The codec is stateless; all methods are static.
 */
public final class FrameCodec {

    private FrameCodec() {}

    /** Shared, thread-safe ObjectMapper. */
    private static final ObjectMapper MAPPER = buildMapper();

    private static ObjectMapper buildMapper() {
        ObjectMapper m = new ObjectMapper();
        m.registerModule(new JavaTimeModule());
        m.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        m.configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return m;
    }

    // -------------------------------------------------------------------------
    // Decode
    // -------------------------------------------------------------------------

    /**
     * Parse a JSON string into a {@link Frame}.
     *
     * @throws FrameDecodeException if the JSON is malformed or {@code "type"} is missing/unknown
     */
    public static Frame decode(String json) {
        if (json == null || json.isBlank()) {
            throw new FrameDecodeException("Frame JSON must not be null or blank");
        }
        try {
            return MAPPER.readValue(json, Frame.class);
        } catch (Exception e) {
            throw new FrameDecodeException("Failed to decode frame: " + e.getMessage(), e);
        }
    }

    // -------------------------------------------------------------------------
    // Encode
    // -------------------------------------------------------------------------

    /**
     * Serialize a {@link Frame} to a JSON string.
     *
     * @throws FrameEncodeException if serialization fails
     */
    public static String encode(Frame frame) {
        if (frame == null) {
            throw new FrameEncodeException("Cannot encode null frame");
        }
        try {
            return MAPPER.writeValueAsString(frame);
        } catch (Exception e) {
            throw new FrameEncodeException("Failed to encode frame: " + e.getMessage(), e);
        }
    }

    // -------------------------------------------------------------------------
    // Factory helpers
    // -------------------------------------------------------------------------

    /**
     * Build a successful {@link ResponseFrame} whose payload is the serialized form of {@code value}.
     */
    public static ResponseFrame okResponse(String requestId, Object value) {
        JsonNode payload = MAPPER.valueToTree(value);
        return ResponseFrame.ok(requestId, payload);
    }

    /**
     * Build an error {@link ResponseFrame}.
     */
    public static ResponseFrame errorResponse(String requestId, String code, String message) {
        return ResponseFrame.error(requestId, code, message);
    }

    /**
     * Build a server-push {@link EventFrame}, serializing {@code payload} to a JsonNode.
     */
    public static EventFrame event(String eventName, Object payload, long seq) {
        JsonNode node = MAPPER.valueToTree(payload);
        return new EventFrame(eventName, node, seq);
    }

    // -------------------------------------------------------------------------
    // Accessors (for tests / internal use)
    // -------------------------------------------------------------------------

    /** Expose the shared mapper for callers that need to read typed params from {@code JsonNode}. */
    public static ObjectMapper mapper() {
        return MAPPER;
    }

    // -------------------------------------------------------------------------
    // Exceptions
    // -------------------------------------------------------------------------

    public static final class FrameDecodeException extends RuntimeException {
        public FrameDecodeException(String msg)                  { super(msg); }
        public FrameDecodeException(String msg, Throwable cause) { super(msg, cause); }
    }

    public static final class FrameEncodeException extends RuntimeException {
        public FrameEncodeException(String msg)                  { super(msg); }
        public FrameEncodeException(String msg, Throwable cause) { super(msg, cause); }
    }
}
