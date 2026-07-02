package com.urlshortener.backend.agentic.agents;

import com.urlshortener.backend.agentic.core.AgentResult;
import com.urlshortener.backend.agentic.core.ExecutionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class RequirementAgentTest {

    private RequirementAgent agent;

    @BeforeEach
    void setUp() {
        agent = new RequirementAgent();
    }

    @Test
    void execute_unambiguousRequirement_returnsSuccessNoAmbiguities() {
        ExecutionContext context = new ExecutionContext("wf-001",
                "Build a URL shortener with create and redirect endpoints.");

        AgentResult result = agent.execute(context);

        assertThat(result.isSuccess()).isTrue();
        assertThat((List<?>) context.get("ambiguities")).isEmpty();
        assertThat(context.get("requirementAnalyzed")).isEqualTo(true);
    }

    @Test
    void execute_requirementWithExpiry_flagsExpiryAmbiguity() {
        ExecutionContext context = new ExecutionContext("wf-002",
                "URLs should expire automatically.");

        AgentResult result = agent.execute(context);

        assertThat(result.isSuccess()).isTrue();
        List<?> ambiguities = (List<?>) context.get("ambiguities");
        assertThat(ambiguities).isNotEmpty();
        assertThat(ambiguities.stream().anyMatch(a -> a.toString().toLowerCase().contains("expir")))
                .isTrue();
    }

    @Test
    void execute_requirementWithQr_flagsQrAmbiguity() {
        ExecutionContext context = new ExecutionContext("wf-003",
                "Add QR code generation to the URL shortener.");

        AgentResult result = agent.execute(context);

        assertThat(result.isSuccess()).isTrue();
        List<?> ambiguities = (List<?>) context.get("ambiguities");
        assertThat(ambiguities).isNotEmpty();
    }

    @Test
    void execute_multipleAmbiguousKeywords_flagsAll() {
        ExecutionContext context = new ExecutionContext("wf-004",
                "Add QR codes, analytics, and URL expiry to the service.");

        AgentResult result = agent.execute(context);

        assertThat(result.isSuccess()).isTrue();
        List<?> ambiguities = (List<?>) context.get("ambiguities");
        assertThat(ambiguities.size()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void execute_emptyRequirement_returnsFailure() {
        ExecutionContext context = new ExecutionContext("wf-005", "");

        AgentResult result = agent.execute(context);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorDetail()).contains("empty");
    }

    @Test
    void execute_nullRequirement_returnsFailure() {
        ExecutionContext context = new ExecutionContext("wf-006", null);

        AgentResult result = agent.execute(context);

        assertThat(result.isSuccess()).isFalse();
    }

    @Test
    void execute_writesNormalizedRequirementToContext() {
        ExecutionContext context = new ExecutionContext("wf-007",
                "Build a URL shortener.");

        agent.execute(context);

        assertThat(context.getString("normalizedRequirement")).isNotBlank();
        assertThat(context.getString("normalizedRequirement"))
                .contains("Build a URL shortener.");
    }
}
