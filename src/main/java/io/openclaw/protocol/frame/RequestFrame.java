package io.openclaw.protocol.frame;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import io.openclaw.protocol.ProtocolConstants;

/**
 * Client-to-server RPC request frame.
 *
 * <pre>{@code
 * {
 *   "type":   "req",
 *   "id":     "<uuid — idempotency key>",
 *   "method": "<rpc-method-name>",
 *   "params": { ... }
 * }
 * }</pre>
 *
 * <p>The {@code id} field doubles as an idempotency key: the server caches
 * recent responses and will replay the cached result on duplicate ids.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class RequestFrame implements Frame {

    private String type = ProtocolConstants.TYPE_REQ;
    private String id;
    private String method;
    private JsonNode params;

    public RequestFrame() {}

    public RequestFrame(String id, String method, JsonNode params) {
        this.id = id;
        this.method = method;
        this.params = params;
    }

    @Override
    public String getType()        { return type; }
    public void setType(String t)  { this.type = t; }

    public String getId()          { return id; }
    public void setId(String id)   { this.id = id; }

    public String getMethod()            { return method; }
    public void setMethod(String method) { this.method = method; }

    public JsonNode getParams()            { return params; }
    public void setParams(JsonNode params) { this.params = params; }
}
