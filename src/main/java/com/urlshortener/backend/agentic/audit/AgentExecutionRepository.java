package com.urlshortener.backend.agentic.audit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AgentExecutionRepository extends JpaRepository<AgentExecution, Long> {
    List<AgentExecution> findByWorkflowIdOrderByIdAsc(String workflowId);
}
