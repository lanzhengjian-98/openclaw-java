package io.openclaw.protocol.frame;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * Sealed base type for all WebSocket protocol frames.
 *
 * <p>Frames are discriminated by the {@code "type"} field:
 * <ul>
 *   <li>{@code "req"}   — {@link RequestFrame}</li>
 *   <li>{@code "res"}   — {@link ResponseFrame}</li>
 *   <li>{@code "event"} — {@link EventFrame}</li>
 * </ul>
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type", visible = true)
@JsonSubTypes({
    @JsonSubTypes.Type(value = RequestFrame.class,  name = "req"),
    @JsonSubTypes.Type(value = ResponseFrame.class, name = "res"),
    @JsonSubTypes.Type(value = EventFrame.class,    name = "event")
})
public sealed interface Frame permits RequestFrame, ResponseFrame, EventFrame {

    /** The frame type discriminator value. */
    String getType();
}
