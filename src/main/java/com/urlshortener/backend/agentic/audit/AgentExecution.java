package com.urlshortener.backend.agentic.audit;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "agent_executions")
public class AgentExecution {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "workflow_id", nullable = false, length = 64)
    private String workflowId;
    @Column(name = "node_name", nullable = false, length = 50)
    private String nodeName;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ExecutionStatus status;
    @Column(name = "attempt", nullable = false)
    private int attempt = 1;
    @Column(name = "started_at")
    private LocalDateTime startedAt;
    @Column(name = "completed_at")
    private LocalDateTime completedAt;
    @Column(name = "input_context", columnDefinition = "TEXT")
    private String inputContext;
    @Column(name = "output_context", columnDefinition = "TEXT")
    private String outputContext;
    @Column(name = "decision_rationale", columnDefinition = "TEXT")
    private String decisionRationale;
    @Column(name = "error_detail", columnDefinition = "TEXT")
    private String errorDetail;

    protected AgentExecution() {}
    public AgentExecution(String workflowId, String nodeName, int attempt) {
        this.workflowId = workflowId; this.nodeName = nodeName;
        this.attempt = attempt; this.status = ExecutionStatus.PENDING;
    }
    public void markRunning() { this.status = ExecutionStatus.RUNNING; this.startedAt = LocalDateTime.now(); }
    public void markSucceeded(String outputContext, String rationale) {
        this.status = ExecutionStatus.SUCCEEDED; this.outputContext = outputContext;
        this.decisionRationale = rationale; this.completedAt = LocalDateTime.now();
    }
    public void markFailed(String errorDetail) {
        this.status = ExecutionStatus.FAILED; this.errorDetail = errorDetail; this.completedAt = LocalDateTime.now();
    }
    public void markRetrying() { this.status = ExecutionStatus.RETRYING; }
    public void markRolledBack(String rationale) {
        this.status = ExecutionStatus.ROLLED_BACK; this.decisionRationale = rationale; this.completedAt = LocalDateTime.now();
    }
    public void markSkipped(String rationale) {
        this.status = ExecutionStatus.SKIPPED; this.decisionRationale = rationale; this.completedAt = LocalDateTime.now();
    }
    public Long getId() { return id; }
    public String getWorkflowId() { return workflowId; }
    public String getNodeName() { return nodeName; }
    public ExecutionStatus getStatus() { return status; }
    public int getAttempt() { return attempt; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public String getInputContext() { return inputContext; }
    public void setInputContext(String inputContext) { this.inputContext = inputContext; }
    public String getOutputContext() { return outputContext; }
    public String getDecisionRationale() { return decisionRationale; }
    public String getErrorDetail() { return errorDetail; }

    public enum ExecutionStatus { PENDING, RUNNING, SUCCEEDED, FAILED, RETRYING, ROLLED_BACK, SKIPPED }
}
