package io.openclaw.protocol.frame;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Error payload included in a {@link ResponseFrame} when {@code ok == false}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RpcError {

    private String code;
    private String message;
    private JsonNode details;

    public RpcError() {}

    public RpcError(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public RpcError(String code, String message, JsonNode details) {
        this.code = code;
        this.message = message;
        this.details = details;
    }

    public String getCode()       { return code; }
    public void setCode(String code) { this.code = code; }

    public String getMessage()          { return message; }
    public void setMessage(String message) { this.message = message; }

    public JsonNode getDetails()           { return details; }
    public void setDetails(JsonNode details) { this.details = details; }
}
