package com.urlshortener.backend.agentic.audit;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.urlshortener.backend.agentic.core.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AuditLogger {
    private static final Logger log = LoggerFactory.getLogger(AuditLogger.class);
    private final AgentExecutionRepository executionRepository;
    private final ObjectMapper objectMapper;
    public AuditLogger(AgentExecutionRepository executionRepository, ObjectMapper objectMapper) {
        this.executionRepository = executionRepository; this.objectMapper = objectMapper;
    }
    public AgentExecution recordStart(String workflowId, String nodeName, int attempt, ExecutionContext context) {
        AgentExecution record = new AgentExecution(workflowId, nodeName, attempt);
        record.markRunning(); record.setInputContext(toJson(context.snapshot()));
        return executionRepository.save(record);
    }
    public void recordSuccess(AgentExecution record, AgentResult result, ExecutionContext context) {
        record.markSucceeded(toJson(context.snapshot()), result.getRationale()); executionRepository.save(record);
        log.info("Workflow {} | Node {} | SUCCESS | {}", record.getWorkflowId(), record.getNodeName(), result.getSummary());
    }
    public void recordFailure(AgentExecution record, AgentResult result) {
        record.markFailed(result.getErrorDetail()); executionRepository.save(record);
        log.error("Workflow {} | Node {} | FAILED | {}", record.getWorkflowId(), record.getNodeName(), result.getErrorDetail());
    }
    public void recordRetry(AgentExecution record) {
        record.markRetrying(); executionRepository.save(record);
        log.warn("Workflow {} | Node {} | RETRYING (attempt {})", record.getWorkflowId(), record.getNodeName(), record.getAttempt());
    }
    public void recordRollback(String workflowId, String nodeName, String reason) {
        AgentExecution record = new AgentExecution(workflowId, nodeName, 0); record.markRolledBack(reason); executionRepository.save(record);
        log.warn("Workflow {} | Node {} | ROLLED_BACK | {}", workflowId, nodeName, reason);
    }
    public void recordRollbackFailure(String workflowId, String nodeName, String error) {
        log.error("Workflow {} | Node {} | ROLLBACK_FAILED | {}", workflowId, nodeName, error);
    }
    public void recordSkipped(AgentExecution record, String reason) {
        record.markSkipped(reason); executionRepository.save(record);
    }
    public void recordApprovalRequested(String workflowId, String nodeName) {
        log.info("Workflow {} | Node {} | AWAITING_APPROVAL", workflowId, nodeName);
    }
    private String toJson(Object obj) { try { return objectMapper.writeValueAsString(obj); } catch (JsonProcessingException e) { return "{}"; } }
}
