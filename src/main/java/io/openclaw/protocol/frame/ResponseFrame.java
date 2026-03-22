package io.openclaw.protocol.frame;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import io.openclaw.protocol.ProtocolConstants;

/**
 * Server-to-client RPC response frame.
 *
 * <p>Success:
 * <pre>{@code
 * { "type": "res", "id": "...", "ok": true, "payload": { ... } }
 * }</pre>
 *
 * <p>Error:
 * <pre>{@code
 * { "type": "res", "id": "...", "ok": false, "error": { "code": "...", "message": "..." } }
 * }</pre>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class ResponseFrame implements Frame {

    private String type = ProtocolConstants.TYPE_RES;
    private String id;
    private boolean ok;
    private JsonNode payload;
    private RpcError error;

    public ResponseFrame() {}

    private ResponseFrame(String id, boolean ok, JsonNode payload, RpcError error) {
        this.id = id;
        this.ok = ok;
        this.payload = payload;
        this.error = error;
    }

    /** Build a successful response with a JSON payload. */
    public static ResponseFrame ok(String id, JsonNode payload) {
        return new ResponseFrame(id, true, payload, null);
    }

    /** Build an error response. */
    public static ResponseFrame error(String id, String code, String message) {
        return new ResponseFrame(id, false, null, new RpcError(code, message));
    }

    /** Build an error response with structured details. */
    public static ResponseFrame error(String id, String code, String message, JsonNode details) {
        return new ResponseFrame(id, false, null, new RpcError(code, message, details));
    }

    @Override
    public String getType()       { return type; }
    public void setType(String t) { this.type = t; }

    public String getId()         { return id; }
    public void setId(String id)  { this.id = id; }

    public boolean isOk()           { return ok; }
    public void setOk(boolean ok)   { this.ok = ok; }

    public JsonNode getPayload()              { return payload; }
    public void setPayload(JsonNode payload)  { this.payload = payload; }

    public RpcError getError()             { return error; }
    public void setError(RpcError error)   { this.error = error; }
}
