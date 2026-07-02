package com.urlshortener.backend.agentic.core;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class WorkflowState {
    private final ExecutionContext context;
    private final List<GraphNode> nodes;
    private final List<GraphNode> executed = new ArrayList<>();
    private final Set<String> running = ConcurrentHashMap.newKeySet();
    private final Set<String> completed = ConcurrentHashMap.newKeySet();
    private volatile OrchestrationEngine.WorkflowStatus status = OrchestrationEngine.WorkflowStatus.RUNNING;

    public WorkflowState(ExecutionContext context, List<GraphNode> nodes) {
        this.context = context; this.nodes = nodes;
    }
    public ExecutionContext context() { return context; }
    public List<GraphNode> nodes() { return nodes; }
    public List<GraphNode> executedNodes() { return executed; }
    public void markRunning(String name) { running.add(name); }
    public void markCompleted(String name) {
        running.remove(name); completed.add(name);
        nodes.stream().filter(n -> n.getName().equals(name)).findFirst().ifPresent(executed::add);
    }
    public boolean isRunning(String name) { return running.contains(name); }
    public boolean hasRunningNodes() { return !running.isEmpty(); }
    public OrchestrationEngine.WorkflowStatus getStatus() { return status; }
    public void setStatus(OrchestrationEngine.WorkflowStatus status) { this.status = status; }
}
