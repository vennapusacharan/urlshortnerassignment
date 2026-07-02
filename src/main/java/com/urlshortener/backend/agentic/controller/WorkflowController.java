package com.urlshortener.backend.agentic.controller;
import com.urlshortener.backend.agentic.audit.AgentExecution;
import com.urlshortener.backend.agentic.audit.AgentExecutionRepository;
import com.urlshortener.backend.agentic.core.OrchestrationEngine;
import com.urlshortener.backend.agentic.metrics.ReliabilityMetricsCollector;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/agentic")
public class WorkflowController {
    private final OrchestrationEngine engine;
    private final AgentExecutionRepository executionRepository;
    private final ReliabilityMetricsCollector metricsCollector;

    public WorkflowController(OrchestrationEngine engine, AgentExecutionRepository executionRepository, ReliabilityMetricsCollector metricsCollector) {
        this.engine = engine; this.executionRepository = executionRepository; this.metricsCollector = metricsCollector;
    }

    @PostMapping("/workflows")
    public ResponseEntity<Map<String, String>> startWorkflow(@RequestBody Map<String, String> body) {
        String requirementText = body.get("requirementText");
        if (requirementText == null || requirementText.isBlank()) return ResponseEntity.badRequest().build();
        String workflowId = "wf-" + UUID.randomUUID().toString().substring(0, 8);
        engine.startWorkflow(workflowId, requirementText);
        return ResponseEntity.accepted().body(Map.of("workflowId", workflowId, "status", "STARTED"));
    }

    @GetMapping("/workflows/{workflowId}")
    public ResponseEntity<Map<String, Object>> getWorkflow(@PathVariable String workflowId) {
        OrchestrationEngine.WorkflowStatus status = engine.getStatus(workflowId);
        List<AgentExecution> executions = executionRepository.findByWorkflowIdOrderByIdAsc(workflowId);
        return ResponseEntity.ok(Map.of(
            "workflowId", workflowId, "status", status.name(),
            "nodes", executions.stream().map(e -> Map.of(
                "name", e.getNodeName(), "status", e.getStatus().name(),
                "attempt", e.getAttempt(),
                "startedAt", e.getStartedAt() != null ? e.getStartedAt().toString() : "",
                "completedAt", e.getCompletedAt() != null ? e.getCompletedAt().toString() : ""
            )).toList()
        ));
    }

    @GetMapping("/workflows/{workflowId}/audit")
    public ResponseEntity<List<AgentExecution>> getAuditTrail(@PathVariable String workflowId) {
        return ResponseEntity.ok(executionRepository.findByWorkflowIdOrderByIdAsc(workflowId));
    }

    @PostMapping("/workflows/{workflowId}/approve")
    public ResponseEntity<Map<String, String>> approve(@PathVariable String workflowId, @RequestBody Map<String, String> body) {
        engine.approveWorkflow(workflowId, body.getOrDefault("gateName", "ReviewAgent"), body.getOrDefault("approvedBy", "anonymous"), body.getOrDefault("comments", ""));
        return ResponseEntity.ok(Map.of("status", "APPROVED", "workflowId", workflowId));
    }

    @PostMapping("/workflows/{workflowId}/reject")
    public ResponseEntity<Map<String, String>> reject(@PathVariable String workflowId, @RequestBody Map<String, String> body) {
        engine.rejectWorkflow(workflowId, body.getOrDefault("gateName", "ReviewAgent"), body.getOrDefault("rejectedBy", "anonymous"), body.getOrDefault("reason", "No reason provided"));
        return ResponseEntity.ok(Map.of("status", "REJECTED", "workflowId", workflowId));
    }

    @GetMapping("/metrics")
    public ResponseEntity<ReliabilityMetricsCollector.MetricsSummary> getMetrics() {
        return ResponseEntity.ok(metricsCollector.collect());
    }
}
