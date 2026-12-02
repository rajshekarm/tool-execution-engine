package com.engine;

import com.engine.model.*;
import com.engine.registry.*;
import com.engine.scheduler.*;
import com.engine.executor.*;
import com.engine.result.*;
import com.engine.orchestrator.*;
import java.util.concurrent.RejectedExecutionException;

public final class ToolExecutionEngine implements AutoCloseable {
    private final ToolRegistry registry;
    private final ExecutionOrchestrator orchestrator;
    private final DefaultExecutionScheduler scheduler;
    private final DefaultToolExecutor executor;
    private volatile boolean closed;

    public ToolExecutionEngine() {
        registry = new DefaultToolRegistry();
        scheduler = new DefaultExecutionScheduler();
        executor = new DefaultToolExecutor();
        orchestrator = new DefaultExecutionOrchestrator(registry,
            scheduler, executor, new DefaultResultManager());
    }

    public void register(String id, Tool tool) { registry.register(id, tool); }
    public ExecutionHandle submit(ExecutionRequest request) {
        if (closed) {
            throw new RejectedExecutionException("Tool execution engine is closed");
        }
        return orchestrator.submit(request);
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            // Queued requests may still need the executor while the scheduler drains.
            scheduler.close();
        } finally {
            executor.close();
        }
    }
}
