package com.urlshortener.backend.agentic.audit;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "approval_checkpoints")
public class ApprovalCheckpoint {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "workflow_id", nullable = false, length = 64)
    private String workflowId;
    @Column(name = "gate_name", nullable = false, length = 50)
    private String gateName;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ApprovalStatus status;
    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt = LocalDateTime.now();
    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;
    @Column(name = "resolved_by", length = 100)
    private String resolvedBy;
    @Column(name = "comments", columnDefinition = "TEXT")
    private String comments;

    protected ApprovalCheckpoint() {}
    public ApprovalCheckpoint(String workflowId, String gateName) {
        this.workflowId = workflowId; this.gateName = gateName; this.status = ApprovalStatus.AWAITING;
    }
    public void approve(String resolvedBy, String comments) {
        this.status = ApprovalStatus.APPROVED; this.resolvedBy = resolvedBy;
        this.comments = comments; this.resolvedAt = LocalDateTime.now();
    }
    public void reject(String resolvedBy, String comments) {
        this.status = ApprovalStatus.REJECTED; this.resolvedBy = resolvedBy;
        this.comments = comments; this.resolvedAt = LocalDateTime.now();
    }
    public Long getId() { return id; }
    public String getWorkflowId() { return workflowId; }
    public String getGateName() { return gateName; }
    public ApprovalStatus getStatus() { return status; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public String getResolvedBy() { return resolvedBy; }
    public String getComments() { return comments; }

    public enum ApprovalStatus { AWAITING, APPROVED, REJECTED }
}
