package com.urlshortener.backend.agentic.core;
import java.util.*;

public class ExecutionContext {
    private final String workflowId;
    private final String requirementText;
    private final Map<String, Object> outputs = new HashMap<>();
    private volatile boolean abortRequested = false;

    public ExecutionContext(String workflowId, String requirementText) {
        this.workflowId = workflowId; this.requirementText = requirementText;
    }
    public String getWorkflowId() { return workflowId; }
    public String getRequirementText() { return requirementText; }
    public void put(String key, Object value) { outputs.put(key, value); }
    public Object get(String key) { return outputs.get(key); }
    public String getString(String key) { Object val = outputs.get(key); return val != null ? val.toString() : null; }
    public Map<String, Object> snapshot() { return Collections.unmodifiableMap(new HashMap<>(outputs)); }
    public void requestAbort() { this.abortRequested = true; }
    public boolean isAbortRequested() { return abortRequested; }
}
