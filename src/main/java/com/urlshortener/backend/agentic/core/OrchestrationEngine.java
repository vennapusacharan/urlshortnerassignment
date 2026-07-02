package com.urlshortener.backend.agentic.core;
import com.urlshortener.backend.agentic.audit.AgentExecution;
import com.urlshortener.backend.agentic.audit.AuditLogger;
import com.urlshortener.backend.agentic.governance.ApprovalGate;
import com.urlshortener.backend.agentic.governance.RetryPolicy;
import com.urlshortener.backend.agentic.governance.RollbackHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Component
public class OrchestrationEngine {
    private static final Logger log = LoggerFactory.getLogger(OrchestrationEngine.class);
    private final ExecutionGraph graph;
    private final AuditLogger auditLogger;
    private final ApprovalGate approvalGate;
    private final RetryPolicy retryPolicy;
    private final RollbackHandler rollbackHandler;
    private final ConcurrentHashMap<String, WorkflowState> activeWorkflows = new ConcurrentHashMap<>();

    public OrchestrationEngine(ExecutionGraph graph, AuditLogger auditLogger, ApprovalGate approvalGate,
            RetryPolicy retryPolicy, RollbackHandler rollbackHandler) {
        this.graph = graph; this.auditLogger = auditLogger; this.approvalGate = approvalGate;
        this.retryPolicy = retryPolicy; this.rollbackHandler = rollbackHandler;
    }

    @Async
    public void startWorkflow(String workflowId, String requirementText) {
        ExecutionContext context = new ExecutionContext(workflowId, requirementText);
        List<GraphNode> nodes = graph.buildGraph();
        WorkflowState state = new WorkflowState(context, nodes);
        activeWorkflows.put(workflowId, state);
        log.info("Workflow {} STARTED", workflowId);
        executeGraph(state);
    }

    private void executeGraph(WorkflowState state) {
        List<GraphNode> nodes = state.nodes();
        ExecutionContext context = state.context();
        String workflowId = context.getWorkflowId();
        Set<String> completed = new HashSet<>();
        List<GraphNode> executed = new ArrayList<>();
        ExecutorService parallelExecutor = Executors.newFixedThreadPool(2);
        try {
            while (completed.size() < nodes.size()) {
                if (context.isAbortRequested()) {
                    log.warn("Workflow {} safe-stop: abort requested", workflowId);
                    rollbackHandler.rollback(executed, context, "Abort requested");
                    state.setStatus(WorkflowStatus.ABORTED); return;
                }
                List<GraphNode> ready = nodes.stream()
                    .filter(n -> !completed.contains(n.getName()) && !state.isRunning(n.getName()))
                    .filter(n -> completed.containsAll(n.getDependsOn()))
                    .collect(Collectors.toList());
                if (ready.isEmpty()) {
                    if (state.getStatus() == WorkflowStatus.AWAITING_APPROVAL) { log.info("Workflow {} paused at approval gate", workflowId); return; }
                    if (!state.hasRunningNodes()) { log.error("Workflow {} stalled", workflowId); state.setStatus(WorkflowStatus.FAILED); return; }
                    sleep(200); continue;
                }
                if (ready.size() == 1) {
                    GraphNode node = ready.get(0);
                    state.markRunning(node.getName());
                    boolean ok = executeNodeWithRetry(node, context, executed);
                    if (!ok) { rollbackHandler.rollback(executed, context, "Node " + node.getName() + " failed"); state.setStatus(WorkflowStatus.FAILED); return; }
                    if (state.getStatus() == WorkflowStatus.AWAITING_APPROVAL) return;
                    completed.add(node.getName()); state.markCompleted(node.getName());
                } else {
                    List<Future<Boolean>> futures = ready.stream().map(node -> parallelExecutor.submit(() -> {
                        state.markRunning(node.getName());
                        boolean ok = executeNodeWithRetry(node, context, executed);
                        if (ok) state.markCompleted(node.getName());
                        return ok;
                    })).collect(Collectors.toList());
                    boolean allOk = true;
                    for (Future<Boolean> f : futures) { try { if (!f.get()) allOk = false; } catch (Exception e) { allOk = false; } }
                    if (!allOk) { rollbackHandler.rollback(executed, context, "Parallel branch failed"); state.setStatus(WorkflowStatus.FAILED); return; }
                    ready.forEach(n -> completed.add(n.getName()));
                }
            }
            if (state.getStatus() != WorkflowStatus.AWAITING_APPROVAL) { state.setStatus(WorkflowStatus.SUCCEEDED); log.info("Workflow {} SUCCEEDED", workflowId); }
        } finally { parallelExecutor.shutdown(); }
    }

    private boolean executeNodeWithRetry(GraphNode node, ExecutionContext context, List<GraphNode> executed) {
        String workflowId = context.getWorkflowId();
        int attempt = 1;
        while (true) {
            AgentExecution record = auditLogger.recordStart(workflowId, node.getName(), attempt, context);
            AgentResult result = node.getAgent().execute(context);
            if (result.isSuccess() || result.needsApproval()) {
                auditLogger.recordSuccess(record, result, context);
                executed.add(node);
                if (node.requiresApprovalGate() || result.needsApproval()) {
                    approvalGate.requestApproval(workflowId, node.getName());
                    auditLogger.recordApprovalRequested(workflowId, node.getName());
                    activeWorkflows.get(workflowId).setStatus(WorkflowStatus.AWAITING_APPROVAL);
                }
                return true;
            } else {
                auditLogger.recordFailure(record, result);
                if (retryPolicy.shouldRetry(node.getName(), attempt)) { auditLogger.recordRetry(record); sleep(retryPolicy.backoffMs(attempt)); attempt++; }
                else { log.error("Workflow {} | Node {} exhausted retries", workflowId, node.getName()); return false; }
            }
        }
    }

    public void approveWorkflow(String workflowId, String gateName, String approvedBy, String comments) {
        approvalGate.approve(workflowId, gateName, approvedBy, comments);
        WorkflowState state = activeWorkflows.get(workflowId);
        if (state != null) { state.setStatus(WorkflowStatus.RUNNING); state.markCompleted(gateName); executeGraph(state); }
    }

    public void rejectWorkflow(String workflowId, String gateName, String rejectedBy, String reason) {
        approvalGate.reject(workflowId, gateName, rejectedBy, reason);
        WorkflowState state = activeWorkflows.get(workflowId);
        if (state != null) { rollbackHandler.rollback(state.executedNodes(), state.context(), "Review rejected by " + rejectedBy + ": " + reason); state.setStatus(WorkflowStatus.ROLLED_BACK); }
    }

    public WorkflowStatus getStatus(String workflowId) {
        WorkflowState state = activeWorkflows.get(workflowId);
        return state != null ? state.getStatus() : WorkflowStatus.NOT_FOUND;
    }
    public WorkflowState getState(String workflowId) { return activeWorkflows.get(workflowId); }
    private void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    public enum WorkflowStatus { RUNNING, AWAITING_APPROVAL, SUCCEEDED, FAILED, ROLLED_BACK, ABORTED, NOT_FOUND }
}
