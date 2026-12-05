package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.dto.ToolStreamEvent;
import reactor.core.publisher.Sinks;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Request-scoped side channel for tool progress events during {@code /ask/stream}.
 * Stored in {@link org.springframework.ai.chat.client.ChatClientRequest} context.
 * All state transitions and sink emissions are synchronized.
 */
public final class ToolEventBridge {

    private final Sinks.Many<ToolStreamEvent> sink;
    private final Object lock = new Object();
    private List<String> pendingNames = List.of();
    private long startedAtNanos;
    private boolean closed;

    public ToolEventBridge(Sinks.Many<ToolStreamEvent> sink) {
        this.sink = sink;
    }

    public Sinks.Many<ToolStreamEvent> sink() {
        return sink;
    }

    /**
     * Call at the start of each tool-loop iteration (previous tools have finished).
     */
    public void onIterationStart() {
        synchronized (lock) {
            finishPendingLocked();
        }
    }

    /**
     * Emit {@code started} for executable tools about to run in this iteration.
     */
    public void startTools(List<String> names) {
        if (names == null || names.isEmpty()) {
            return;
        }
        synchronized (lock) {
            if (closed) {
                return;
            }
            finishPendingLocked();
            pendingNames = List.copyOf(names);
            startedAtNanos = System.nanoTime();
            for (var name : pendingNames) {
                emitNextLocked(ToolStreamEvent.started(name));
            }
        }
    }

    /**
     * Finish any in-flight tools and complete the sink (normal stream end).
     */
    public void complete() {
        synchronized (lock) {
            if (closed) {
                return;
            }
            finishPendingLocked();
            closed = true;
            sink.tryEmitComplete();
        }
    }

    /**
     * Complete the sink without emitting {@code finished} (cancel / error).
     */
    public void completeAbruptly() {
        synchronized (lock) {
            if (closed) {
                return;
            }
            pendingNames = List.of();
            closed = true;
            sink.tryEmitComplete();
        }
    }

    private void finishPendingLocked() {
        if (pendingNames.isEmpty()) {
            return;
        }
        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAtNanos);
        for (var name : pendingNames) {
            emitNextLocked(ToolStreamEvent.finished(name, durationMs));
        }
        pendingNames = List.of();
    }

    private void emitNextLocked(ToolStreamEvent event) {
        if (closed) {
            return;
        }
        sink.tryEmitNext(event);
    }
}
