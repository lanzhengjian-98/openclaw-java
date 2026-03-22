package io.openclaw.protocol.frame;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import io.openclaw.protocol.ProtocolConstants;

/**
 * Server-to-client push event frame (no request correlation).
 *
 * <pre>{@code
 * {
 *   "type":         "event",
 *   "event":        "<event-name>",
 *   "payload":      { ... },
 *   "seq":          123,
 *   "stateVersion": "optional-opaque-string"
 * }
 * }</pre>
 *
 * <p>Events are not replayed on reconnect; clients must refresh state manually.
 * The {@code seq} field increments monotonically per connection so clients can
 * detect dropped events.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class EventFrame implements Frame {

    private String type = ProtocolConstants.TYPE_EVENT;
    private String event;
    private JsonNode payload;
    private long seq;
    private String stateVersion;

    public EventFrame() {}

    public EventFrame(String event, JsonNode payload, long seq) {
        this.event = event;
        this.payload = payload;
        this.seq = seq;
    }

    public EventFrame(String event, JsonNode payload, long seq, String stateVersion) {
        this.event = event;
        this.payload = payload;
        this.seq = seq;
        this.stateVersion = stateVersion;
    }

    @Override
    public String getType()       { return type; }
    public void setType(String t) { this.type = t; }

    public String getEvent()            { return event; }
    public void setEvent(String event)  { this.event = event; }

    public JsonNode getPayload()              { return payload; }
    public void setPayload(JsonNode payload)  { this.payload = payload; }

    public long getSeq()        { return seq; }
    public void setSeq(long seq){ this.seq = seq; }

    public String getStateVersion()                  { return stateVersion; }
    public void setStateVersion(String stateVersion) { this.stateVersion = stateVersion; }
}
