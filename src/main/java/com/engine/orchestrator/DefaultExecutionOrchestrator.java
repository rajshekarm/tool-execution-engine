package com.engine.orchestrator;

import com.engine.model.*;

import com.engine.registry.ToolRegistry;
import com.engine.scheduler.ExecutionScheduler;

import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.RejectedExecutionException;

import com.engine.executor.ToolExecutor;
import com.engine.result.ResultManager;
public final class DefaultExecutionOrchestrator implements ExecutionOrchestrator {
    private final ToolRegistry registry;
    private final ExecutionScheduler scheduler;
    private final ToolExecutor executor;
    private final ResultManager results;

    public DefaultExecutionOrchestrator(ToolRegistry registry, ExecutionScheduler scheduler, ToolExecutor executor, ResultManager results) {
        this.registry = registry; this.scheduler = scheduler; this.executor = executor; this.results = results;
    }


    public ExecutionHandle submit(ExecutionRequest request) { 
        
        if(request.id() == null) { throw new IllegalArgumentException("ExecutionRequest must have a UUID"); }
        Optional<Tool> tool = this.registry.resolve(request.toolId());
        ExecutionHandle handle = results.create(request);
        if(tool.isEmpty()){
            var failure = new ExecutionResult(request.id(), 
            ExecutionStatus.FAILED,
            null, 
            new IllegalArgumentException("Unknown tool: " + request.toolId()));
            results.complete(failure); 
            return handle;  
        }
        // If the tool exists, continue to scheduling.

        var context = new ExecutionContext(request, tool.get());


        results.update(request.id(), ExecutionStatus.QUEUED);results.update(request.id(), ExecutionStatus.QUEUED);

        // Give the scheduler instructions to run once a slot is available.
        CompletionStage<ExecutionResult> scheduled = scheduler.schedule(() -> {
            results.update(request.id(), ExecutionStatus.RUNNING);
            return executor.invoke(context);
        });

        // Tell Java what to do when the scheduler reports an outcome.
        scheduled.whenComplete((result, error) -> {
            if (error == null) {
                results.complete(result);
            } else {
                Throwable cause = error;
                if (error instanceof CompletionException && error.getCause() != null) {
                    cause = error.getCause();
                }

                ExecutionStatus status = ExecutionStatus.FAILED;
                if (cause instanceof RejectedExecutionException) {
                    status = ExecutionStatus.REJECTED;
                }

                ExecutionResult failure = new ExecutionResult(
                        request.id(), status, null, cause);
                results.complete(failure);
            }
        });

        return handle;


}
}
