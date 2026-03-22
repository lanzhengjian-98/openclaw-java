package io.openclaw.protocol;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.protocol.frame.EventFrame;
import io.openclaw.protocol.frame.Frame;
import io.openclaw.protocol.frame.RequestFrame;
import io.openclaw.protocol.frame.ResponseFrame;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FrameCodecTest {

    // -------------------------------------------------------------------------
    // RequestFrame round-trip
    // -------------------------------------------------------------------------

    @Test
    void encodeDecodeRequestFrame() {
        ObjectNode params = FrameCodec.mapper().createObjectNode();
        params.put("message", "hello");

        RequestFrame original = new RequestFrame("req-001", "agent.send", params);
        String json = FrameCodec.encode(original);

        Frame decoded = FrameCodec.decode(json);

        assertInstanceOf(RequestFrame.class, decoded);
        RequestFrame req = (RequestFrame) decoded;
        assertEquals("req",        req.getType());
        assertEquals("req-001",    req.getId());
        assertEquals("agent.send", req.getMethod());
        assertEquals("hello",      req.getParams().get("message").asText());
    }

    @Test
    void requestFrameTypeFieldIsReq() {
        RequestFrame frame = new RequestFrame("id-1", "ping", null);
        String json = FrameCodec.encode(frame);
        assertTrue(json.contains("\"type\":\"req\""));
    }

    // -------------------------------------------------------------------------
    // ResponseFrame — success
    // -------------------------------------------------------------------------

    @Test
    void encodeDecodeSuccessResponseFrame() {
        ObjectNode payload = FrameCodec.mapper().createObjectNode();
        payload.put("protocol", 3);

        ResponseFrame original = ResponseFrame.ok("res-001", payload);
        String json = FrameCodec.encode(original);

        Frame decoded = FrameCodec.decode(json);

        assertInstanceOf(ResponseFrame.class, decoded);
        ResponseFrame res = (ResponseFrame) decoded;
        assertEquals("res",    res.getType());
        assertEquals("res-001", res.getId());
        assertTrue(res.isOk());
        assertEquals(3, res.getPayload().get("protocol").asInt());
        assertNull(res.getError());
    }

    // -------------------------------------------------------------------------
    // ResponseFrame — error
    // -------------------------------------------------------------------------

    @Test
    void encodeDecodeErrorResponseFrame() {
        ResponseFrame original = ResponseFrame.error("res-002", "UNAUTHORIZED", "Invalid token");
        String json = FrameCodec.encode(original);

        Frame decoded = FrameCodec.decode(json);

        assertInstanceOf(ResponseFrame.class, decoded);
        ResponseFrame res = (ResponseFrame) decoded;
        assertFalse(res.isOk());
        assertEquals("UNAUTHORIZED",   res.getError().getCode());
        assertEquals("Invalid token",  res.getError().getMessage());
        assertNull(res.getPayload());
    }

    @Test
    void errorResponseHasNoPayloadField() {
        ResponseFrame err = ResponseFrame.error("id", "ERR", "msg");
        String json = FrameCodec.encode(err);
        assertFalse(json.contains("\"payload\""), "payload should be absent in error responses");
    }

    @Test
    void successResponseHasNoErrorField() {
        ObjectNode p = FrameCodec.mapper().createObjectNode().put("k", "v");
        ResponseFrame ok = ResponseFrame.ok("id", p);
        String json = FrameCodec.encode(ok);
        assertFalse(json.contains("\"error\""), "error should be absent in success responses");
    }

    // -------------------------------------------------------------------------
    // EventFrame round-trip
    // -------------------------------------------------------------------------

    @Test
    void encodeDecodeEventFrame() {
        ObjectNode payload = FrameCodec.mapper().createObjectNode();
        payload.put("nonce", "abc123");

        EventFrame original = new EventFrame("connect.challenge", payload, 1L);
        String json = FrameCodec.encode(original);

        Frame decoded = FrameCodec.decode(json);

        assertInstanceOf(EventFrame.class, decoded);
        EventFrame ev = (EventFrame) decoded;
        assertEquals("event",             ev.getType());
        assertEquals("connect.challenge", ev.getEvent());
        assertEquals(1L,                  ev.getSeq());
        assertEquals("abc123",            ev.getPayload().get("nonce").asText());
        assertNull(ev.getStateVersion());
    }

    @Test
    void eventFrameWithStateVersion() {
        EventFrame original = new EventFrame("health", FrameCodec.mapper().createObjectNode(), 5L, "v42");
        String json = FrameCodec.encode(original);

        EventFrame ev = (EventFrame) FrameCodec.decode(json);
        assertEquals("v42", ev.getStateVersion());
    }

    @Test
    void eventFrameNullStateVersionOmittedFromJson() {
        EventFrame ev = new EventFrame("ping", FrameCodec.mapper().createObjectNode(), 1L);
        String json = FrameCodec.encode(ev);
        assertFalse(json.contains("stateVersion"), "null stateVersion should not be serialized");
    }

    // -------------------------------------------------------------------------
    // Factory helpers
    // -------------------------------------------------------------------------

    @Test
    void okResponseHelperProducesValidFrame() {
        record MyPayload(String type, int protocol) {}
        ResponseFrame frame = FrameCodec.okResponse("id-x", new MyPayload("hello-ok", 3));

        assertTrue(frame.isOk());
        assertEquals("hello-ok", frame.getPayload().get("type").asText());
        assertEquals(3,           frame.getPayload().get("protocol").asInt());
    }

    @Test
    void errorResponseHelperProducesValidFrame() {
        ResponseFrame frame = FrameCodec.errorResponse("id-y", "METHOD_NOT_FOUND", "Unknown method: foo");

        assertFalse(frame.isOk());
        assertEquals("METHOD_NOT_FOUND",         frame.getError().getCode());
        assertEquals("Unknown method: foo",       frame.getError().getMessage());
    }

    @Test
    void eventHelperSerializesPayload() {
        record Payload(String key) {}
        EventFrame ev = FrameCodec.event("chat", new Payload("val"), 7L);

        assertEquals("chat", ev.getEvent());
        assertEquals(7L,     ev.getSeq());
        assertEquals("val",  ev.getPayload().get("key").asText());
    }

    // -------------------------------------------------------------------------
    // Error cases
    // -------------------------------------------------------------------------

    @Test
    void decodeThrowsOnNullInput() {
        assertThrows(FrameCodec.FrameDecodeException.class, () -> FrameCodec.decode(null));
    }

    @Test
    void decodeThrowsOnBlankInput() {
        assertThrows(FrameCodec.FrameDecodeException.class, () -> FrameCodec.decode("   "));
    }

    @Test
    void decodeThrowsOnMalformedJson() {
        assertThrows(FrameCodec.FrameDecodeException.class, () -> FrameCodec.decode("{not valid json"));
    }

    @Test
    void decodeThrowsOnUnknownType() {
        assertThrows(FrameCodec.FrameDecodeException.class,
                () -> FrameCodec.decode("{\"type\":\"unknown\",\"id\":\"1\"}"));
    }

    @Test
    void encodeThrowsOnNull() {
        assertThrows(FrameCodec.FrameEncodeException.class, () -> FrameCodec.encode(null));
    }

    // -------------------------------------------------------------------------
    // Unknown fields are ignored
    // -------------------------------------------------------------------------

    @Test
    void decodeIgnoresUnknownFields() {
        String json = """
                {"type":"req","id":"x","method":"ping","params":null,"unknownField":"ignored"}
                """;
        assertDoesNotThrow(() -> {
            Frame frame = FrameCodec.decode(json);
            assertInstanceOf(RequestFrame.class, frame);
        });
    }
}
