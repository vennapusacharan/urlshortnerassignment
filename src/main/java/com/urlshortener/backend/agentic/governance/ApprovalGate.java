package com.urlshortener.backend.agentic.governance;
import com.urlshortener.backend.agentic.audit.ApprovalCheckpoint;
import com.urlshortener.backend.agentic.audit.ApprovalCheckpointRepository;
import org.springframework.stereotype.Component;

@Component
public class ApprovalGate {
    private final ApprovalCheckpointRepository checkpointRepository;
    public ApprovalGate(ApprovalCheckpointRepository checkpointRepository) { this.checkpointRepository = checkpointRepository; }

    public void requestApproval(String workflowId, String gateName) {
        checkpointRepository.save(new ApprovalCheckpoint(workflowId, gateName));
    }
    public ApprovalCheckpoint.ApprovalStatus checkStatus(String workflowId, String gateName) {
        return checkpointRepository.findByWorkflowIdAndGateName(workflowId, gateName)
            .map(ApprovalCheckpoint::getStatus).orElse(ApprovalCheckpoint.ApprovalStatus.AWAITING);
    }
    public void approve(String workflowId, String gateName, String resolvedBy, String comments) {
        ApprovalCheckpoint cp = findOrThrow(workflowId, gateName); cp.approve(resolvedBy, comments); checkpointRepository.save(cp);
    }
    public void reject(String workflowId, String gateName, String resolvedBy, String reason) {
        ApprovalCheckpoint cp = findOrThrow(workflowId, gateName); cp.reject(resolvedBy, reason); checkpointRepository.save(cp);
    }
    private ApprovalCheckpoint findOrThrow(String workflowId, String gateName) {
        return checkpointRepository.findByWorkflowIdAndGateName(workflowId, gateName)
            .orElseThrow(() -> new IllegalStateException("No approval checkpoint found for workflow " + workflowId + ", gate " + gateName));
    }
}
