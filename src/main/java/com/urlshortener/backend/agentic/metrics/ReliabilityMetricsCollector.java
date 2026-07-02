package com.urlshortener.backend.agentic.metrics;
import com.urlshortener.backend.agentic.audit.AgentExecution;
import com.urlshortener.backend.agentic.audit.AgentExecutionRepository;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.List;

@Component
public class ReliabilityMetricsCollector {
    private final AgentExecutionRepository executionRepository;
    public ReliabilityMetricsCollector(AgentExecutionRepository executionRepository) { this.executionRepository = executionRepository; }

    public MetricsSummary collect() {
        List<AgentExecution> all = executionRepository.findAll();
        long totalRuns = all.stream().map(AgentExecution::getWorkflowId).distinct().count();
        long succeeded = countByStatus(all, AgentExecution.ExecutionStatus.SUCCEEDED);
        long failed = countByStatus(all, AgentExecution.ExecutionStatus.FAILED);
        long retries = countByStatus(all, AgentExecution.ExecutionStatus.RETRYING);
        long rollbacks = countByStatus(all, AgentExecution.ExecutionStatus.ROLLED_BACK);
        double successRate = totalRuns == 0 ? 0.0 : (double) succeeded / totalRuns * 100;
        double retryRate = totalRuns == 0 ? 0.0 : (double) retries / totalRuns * 100;
        double rollbackRate = totalRuns == 0 ? 0.0 : (double) rollbacks / totalRuns * 100;
        long avgLatencyMs = computeAvgLatencyMs(all);
        long avgMttrMs = computeAvgMttrMs(all);
        return new MetricsSummary(totalRuns, successRate, retryRate, rollbackRate, avgLatencyMs, avgMttrMs);
    }

    private long countByStatus(List<AgentExecution> all, AgentExecution.ExecutionStatus status) {
        return all.stream().filter(e -> e.getStatus() == status).count();
    }
    private long computeAvgLatencyMs(List<AgentExecution> all) {
        List<AgentExecution> done = all.stream().filter(e -> e.getStatus() == AgentExecution.ExecutionStatus.SUCCEEDED && e.getStartedAt() != null && e.getCompletedAt() != null).toList();
        if (done.isEmpty()) return 0;
        return done.stream().mapToLong(e -> Duration.between(e.getStartedAt(), e.getCompletedAt()).toMillis()).sum() / done.size();
    }
    private long computeAvgMttrMs(List<AgentExecution> all) {
        List<AgentExecution> failed = all.stream().filter(e -> e.getStatus() == AgentExecution.ExecutionStatus.FAILED && e.getStartedAt() != null && e.getCompletedAt() != null).toList();
        if (failed.isEmpty()) return 0;
        return failed.stream().mapToLong(e -> Duration.between(e.getStartedAt(), e.getCompletedAt()).toMillis()).sum() / failed.size();
    }

    public record MetricsSummary(long totalRuns, double successRate, double retryRate, double rollbackRate, long avgLatencyMs, long avgMttrMs) {}
}
