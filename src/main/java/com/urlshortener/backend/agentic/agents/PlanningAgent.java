package com.urlshortener.backend.agentic.agents;
import com.urlshortener.backend.agentic.core.*;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class PlanningAgent implements Agent {
    @Override public String getName() { return "PlanningAgent"; }
    @Override
    public AgentResult execute(ExecutionContext context) {
        if (!Boolean.TRUE.equals(context.get("requirementAnalyzed"))) return AgentResult.failure("RequirementAgent did not complete successfully.");
        String normalized = context.getString("normalizedRequirement");
        List<Task> tasks = generateTasks(normalized);
        List<String> impactedModules = identifyImpactedModules(normalized);
        context.put("taskPlan", tasks.stream().map(Task::toString).toList());
        context.put("impactedModules", impactedModules);
        context.put("planningComplete", true);
        return AgentResult.success("Task plan generated: " + tasks.size() + " tasks",
            "Generated " + tasks.size() + " tasks across " + impactedModules.size() + " impacted modules.");
    }
    private List<Task> generateTasks(String normalized) {
        return List.of(
            new Task("T1","Design/verify API contracts","NONE","DESIGN"),
            new Task("T2","Update entity/schema if required","T1","IMPLEMENTATION"),
            new Task("T3","Implement service layer changes","T2","IMPLEMENTATION"),
            new Task("T4","Implement controller changes","T3","IMPLEMENTATION"),
            new Task("T5","Write unit tests","T4","TESTING"),
            new Task("T6","Write integration tests","T4","TESTING"),
            new Task("T7","Update API documentation","T4","DOCUMENTATION"),
            new Task("T8","Update EngineeringDecisions.md","T4","DOCUMENTATION"),
            new Task("T9","Review gate: human sign-off","T5,T6,T7,T8","REVIEW")
        );
    }
    private List<String> identifyImpactedModules(String normalized) {
        List<String> modules = new ArrayList<>();
        String lower = normalized.toLowerCase();
        if (lower.contains("qr")) { modules.addAll(List.of("ShortUrlController","ShortUrlService","ShortUrlResponse (DTO)")); }
        if (lower.contains("expir")) { modules.addAll(List.of("ShortUrl (entity)","ExpiryCleanupScheduler","ShortUrlService.resolveAndRecordClick")); }
        if (lower.contains("analytic")) { modules.addAll(List.of("ClickEventRepository","AnalyticsService","AnalyticsController")); }
        if (modules.isEmpty()) { modules.addAll(List.of("ShortUrlService","ShortUrlController")); }
        return modules;
    }
    private record Task(String id, String description, String dependsOn, String phase) {
        public String toString() { return "[" + id + "] " + description + " | depends: " + dependsOn + " | phase: " + phase; }
    }
}
