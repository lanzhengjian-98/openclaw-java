package io.openclaw.llm;

import java.util.stream.Stream;

/**
 * Abstraction over a large-language-model backend.
 *
 * <p>Implementations must be thread-safe; a single provider instance may be
 * shared across concurrent agent turns.
 */
public interface LlmProvider {

    /**
     * Returns the provider's human-readable name (e.g. {@code "anthropic"}).
     */
    String getName();

    /**
     * Sends {@code request} to the model and returns a <em>lazy</em> ordered
     * stream of {@link LlmDelta} events.
     *
     * <p>The stream always ends with exactly one {@link LlmDelta.Stop} delta.
     * Callers must consume the stream to completion (or close it) to release
     * any underlying I/O resources.
     *
     * @param request the fully-specified generation request
     * @return ordered stream of deltas; never {@code null}
     * @throws LlmException if the provider rejects the request or encounters
     *                      a non-retryable error
     */
    Stream<LlmDelta> stream(LlmRequest request);

    // -------------------------------------------------------------------------
    // Exception type
    // -------------------------------------------------------------------------

    /** Thrown when the provider returns a non-retryable error. */
    class LlmException extends RuntimeException {

        private final String errorCode;

        public LlmException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        public LlmException(String errorCode, String message, Throwable cause) {
            super(message, cause);
            this.errorCode = errorCode;
        }

        /** Provider-specific error code (e.g. {@code "rate_limit_error"}). */
        public String getErrorCode() { return errorCode; }
    }
}
