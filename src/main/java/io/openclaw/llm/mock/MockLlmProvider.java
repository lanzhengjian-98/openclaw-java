package io.openclaw.llm.mock;

import io.openclaw.llm.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.stream.Stream;

/**
 * A deterministic {@link LlmProvider} for use in tests.
 *
 * <p>Usage — enqueue replies before calling {@link #stream}:
 * <pre>
 *   MockLlmProvider mock = new MockLlmProvider();
 *   mock.enqueueText("Hello from the model.");
 *   Stream&lt;LlmDelta&gt; deltas = mock.stream(request);
 * </pre>
 *
 * <p>Each {@code enqueue*} call defines one complete response.
 * If {@link #stream} is called when the queue is empty, an
 * {@link LlmProvider.LlmException} is thrown (code {@code "mock_empty"}).
 */
public class MockLlmProvider implements LlmProvider {

    private final BlockingQueue<List<LlmDelta>> replyQueue = new LinkedBlockingQueue<>();
    private final List<LlmRequest> capturedRequests = new ArrayList<>();

    // -------------------------------------------------------------------------
    // LlmProvider
    // -------------------------------------------------------------------------

    @Override
    public String getName() { return "mock"; }

    @Override
    public Stream<LlmDelta> stream(LlmRequest request) {
        capturedRequests.add(request);
        List<LlmDelta> reply = replyQueue.poll();
        if (reply == null) {
            throw new LlmException("mock_empty", "MockLlmProvider: no more replies enqueued");
        }
        return reply.stream();
    }

    // -------------------------------------------------------------------------
    // Test helpers — enqueue
    // -------------------------------------------------------------------------

    /**
     * Enqueues a simple text reply followed by a {@link LlmDelta.Stop} with
     * {@link StopReason#END_TURN} and the given usage.
     */
    public void enqueueText(String text, LlmUsage usage) {
        replyQueue.add(List.of(
            new LlmDelta.Text(text),
            new LlmDelta.Stop(StopReason.END_TURN, usage)
        ));
    }

    /** Convenience overload with zero usage. */
    public void enqueueText(String text) {
        enqueueText(text, new LlmUsage(10, 5));
    }

    /**
     * Enqueues a tool-call reply followed by a {@link LlmDelta.Stop} with
     * {@link StopReason#TOOL_USE}.
     */
    public void enqueueToolCall(String callId, String toolName, String inputJson) {
        replyQueue.add(List.of(
            new LlmDelta.ToolCallStart(callId, toolName),
            new LlmDelta.ToolCallInput(callId, inputJson),
            new LlmDelta.Stop(StopReason.TOOL_USE, new LlmUsage(20, 10))
        ));
    }

    /** Enqueues a custom sequence of deltas as-is. */
    public void enqueue(List<LlmDelta> deltas) {
        replyQueue.add(new ArrayList<>(deltas));
    }

    // -------------------------------------------------------------------------
    // Test helpers — inspect
    // -------------------------------------------------------------------------

    /** Returns the requests that have been passed to {@link #stream} so far. */
    public List<LlmRequest> getCapturedRequests() {
        return List.copyOf(capturedRequests);
    }

    /** Returns the last request passed to {@link #stream}, or throws if none. */
    public LlmRequest lastRequest() {
        if (capturedRequests.isEmpty()) throw new IllegalStateException("No requests captured yet");
        return capturedRequests.get(capturedRequests.size() - 1);
    }

    /** Number of replies still waiting in the queue. */
    public int pendingReplies() { return replyQueue.size(); }

    /** Clears captured requests and pending replies. */
    public void reset() {
        capturedRequests.clear();
        replyQueue.clear();
    }
}
