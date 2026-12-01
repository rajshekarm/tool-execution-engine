package com.engine.result;

import com.engine.model.ExecutionHandle;
import com.engine.model.ExecutionRequest;
import com.engine.model.ExecutionResult;
import com.engine.model.ExecutionStatus;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class DefaultResultManager implements ResultManager {
    private final ConcurrentMap<UUID, PendingExecution> pending = new ConcurrentHashMap<>();

    @Override
    public ExecutionHandle create(ExecutionRequest request) {
        UUID id = Objects.requireNonNull(request, "request").id();
        var execution = new PendingExecution();
        if (pending.putIfAbsent(id, execution) != null) {
            throw new IllegalArgumentException("Execution is already pending: " + id);
        }
        return new ExecutionHandle(id, execution.future.minimalCompletionStage());
    }

    @Override
    public void update(UUID id, ExecutionStatus status) {
        if (status != ExecutionStatus.QUEUED && status != ExecutionStatus.RUNNING) {
            throw new IllegalArgumentException("Expected QUEUED or RUNNING: " + status);
        }
        pending.computeIfPresent(id, (key, execution) -> {
            if (execution.status == status) {
                return execution;
            }
            ExecutionStatus expected = status == ExecutionStatus.QUEUED
                    ? ExecutionStatus.RECEIVED : ExecutionStatus.QUEUED;
            if (execution.status != expected) {
                throw new IllegalStateException(
                        "Invalid execution transition: " + execution.status + " -> " + status);
            }
            execution.status = status;
            return execution;
        });
    }

    @Override
    public void complete(ExecutionResult result) {
        switch (result.status()) {
            case SUCCEEDED, FAILED, REJECTED -> {
                // Claim completion before invoking any caller callbacks.
                PendingExecution execution = pending.remove(result.id());
                if (execution != null) {
                    execution.future.complete(result);
                }
            }
            default -> throw new IllegalArgumentException(
                    "Expected a terminal result: " + result.status());
        }
    }

    private static final class PendingExecution {
        private final CompletableFuture<ExecutionResult> future = new CompletableFuture<>();
        private ExecutionStatus status = ExecutionStatus.RECEIVED;
    }
}
