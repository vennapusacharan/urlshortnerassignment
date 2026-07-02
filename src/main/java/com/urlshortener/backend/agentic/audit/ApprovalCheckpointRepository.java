package com.urlshortener.backend.agentic.audit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ApprovalCheckpointRepository extends JpaRepository<ApprovalCheckpoint, Long> {
    Optional<ApprovalCheckpoint> findByWorkflowIdAndGateName(String workflowId, String gateName);
}
