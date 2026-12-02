package com.engine.orchestrator;

import com.engine.model.*;

import com.engine.registry.ToolRegistry;
import com.engine.scheduler.ExecutionScheduler;

import java.util.Optional;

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
        ExecutionHandle handle = results.create(request);
        Optional<Tool> tool = this.registry.resolve(request.toolId());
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


        results.update(request.id(), ExecutionStatus.QUEUED);

        scheduler.schedule(()-> {
            results.update(request.id(), ExecutionStatus.RUNNING);
                return executor.invoke(context);
        }).whenComplete((result, error) -> {
            if (error == null) {
                results.complete(result); 
                return;
            }
        });


}
}
