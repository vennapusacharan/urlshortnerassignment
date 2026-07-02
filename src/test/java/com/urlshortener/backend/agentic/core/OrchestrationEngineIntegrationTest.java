package com.urlshortener.backend.agentic.core;

import com.urlshortener.backend.agentic.audit.AgentExecutionRepository;
import com.urlshortener.backend.agentic.audit.ApprovalCheckpointRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration test for the orchestration engine.
 * Verifies the full workflow runs against the real Spring context
 * and H2 in-memory database.
 *
 * Note: startWorkflow() is @Async — tests wait with Thread.sleep().
 * A production test suite would use Awaitility for more robust async assertions.
 * Documented as a known test limitation.
 */
@SpringBootTest
@ActiveProfiles("test")
class OrchestrationEngineIntegrationTest {

    @Autowired
    private OrchestrationEngine engine;

    @Autowired
    private AgentExecutionRepository executionRepository;

    @Autowired
    private ApprovalCheckpointRepository checkpointRepository;

    @Test
    void startWorkflow_unambiguousRequirement_runsToApprovalGate() throws InterruptedException {
        String workflowId = "wf-test-" + UUID.randomUUID().toString().substring(0, 8);

        engine.startWorkflow(workflowId, "Build a URL shortener service.");

        // Wait for async execution to reach the approval gate
        Thread.sleep(2000);

        OrchestrationEngine.WorkflowStatus status = engine.getStatus(workflowId);

        // Should be AWAITING_APPROVAL — ReviewAgent signals NEEDS_APPROVAL
        assertThat(status).isEqualTo(OrchestrationEngine.WorkflowStatus.AWAITING_APPROVAL);

        // All 5 nodes before ReviewAgent should have audit records
        var executions = executionRepository.findByWorkflowIdOrderByIdAsc(workflowId);
        assertThat(executions).isNotEmpty();

        // RequirementAgent must have run
        assertThat(executions.stream()
                .anyMatch(e -> e.getNodeName().equals("RequirementAgent")
                        && e.getStatus().name().equals("SUCCEEDED")))
                .isTrue();

        // Approval checkpoint should exist
        var checkpoint = checkpointRepository
                .findByWorkflowIdAndGateName(workflowId, "ReviewAgent");
        assertThat(checkpoint).isPresent();
        assertThat(checkpoint.get().getStatus().name()).isEqualTo("AWAITING");
    }

    @Test
    void approveWorkflow_afterApprovalGate_completesSuccessfully() throws InterruptedException {
        String workflowId = "wf-approve-" + UUID.randomUUID().toString().substring(0, 8);

        engine.startWorkflow(workflowId, "Build a URL shortener service.");
        Thread.sleep(2000);

        assertThat(engine.getStatus(workflowId))
                .isEqualTo(OrchestrationEngine.WorkflowStatus.AWAITING_APPROVAL);

        engine.approveWorkflow(workflowId, "ReviewAgent", "Charan", "All good.");
        Thread.sleep(500);

        assertThat(engine.getStatus(workflowId))
                .isEqualTo(OrchestrationEngine.WorkflowStatus.SUCCEEDED);
    }

    @Test
    void rejectWorkflow_afterApprovalGate_triggersRollback() throws InterruptedException {
        String workflowId = "wf-reject-" + UUID.randomUUID().toString().substring(0, 8);

        engine.startWorkflow(workflowId, "Build a URL shortener service.");
        Thread.sleep(2000);

        assertThat(engine.getStatus(workflowId))
                .isEqualTo(OrchestrationEngine.WorkflowStatus.AWAITING_APPROVAL);

        engine.rejectWorkflow(workflowId, "ReviewAgent", "Charan", "Tests need improvement.");
        Thread.sleep(200);

        assertThat(engine.getStatus(workflowId))
                .isEqualTo(OrchestrationEngine.WorkflowStatus.ROLLED_BACK);
    }

    @Test
    void startWorkflow_ambiguousRequirement_stillProceedsWithDefaults() throws InterruptedException {
        String workflowId = "wf-ambig-" + UUID.randomUUID().toString().substring(0, 8);

        // Ambiguous requirement — RequirementAgent flags it but still succeeds with defaults
        engine.startWorkflow(workflowId, "URLs should expire automatically.");
        Thread.sleep(2000);

        OrchestrationEngine.WorkflowStatus status = engine.getStatus(workflowId);

        // Should reach approval gate — ambiguities logged, not blocking
        assertThat(status).isEqualTo(OrchestrationEngine.WorkflowStatus.AWAITING_APPROVAL);

        var executions = executionRepository.findByWorkflowIdOrderByIdAsc(workflowId);
        var reqExec = executions.stream()
                .filter(e -> e.getNodeName().equals("RequirementAgent"))
                .findFirst();

        assertThat(reqExec).isPresent();
        // Decision rationale should mention ambiguities
        assertThat(reqExec.get().getDecisionRationale()).contains("ambiguit");
    }
}
