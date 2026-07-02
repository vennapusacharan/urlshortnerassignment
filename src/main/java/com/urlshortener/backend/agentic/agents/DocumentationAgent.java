package com.urlshortener.backend.agentic.agents;
import com.urlshortener.backend.agentic.core.*;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class DocumentationAgent implements Agent {
    @Override public String getName() { return "DocumentationAgent"; }
    @Override
    public AgentResult execute(ExecutionContext context) {
        if (!Boolean.TRUE.equals(context.get("implementationComplete"))) return AgentResult.failure("CodingAgent did not complete.");
        String normalized = context.getString("normalizedRequirement");
        List<?> impactedModules = (List<?>) context.get("impactedModules");
        List<?> ambiguities = (List<?>) context.get("ambiguities");
        context.put("apiChangeSummary", "API CHANGE SUMMARY\nRequirement: " + firstLine(normalized) + "\nImpacted: " + impactedModules);
        context.put("decisionLogEntry", "DECISION ENTRY\nRequirement: " + firstLine(normalized) + "\nAmbiguities resolved: " + ambiguities);
        context.put("changelogEntry", "- " + firstLine(normalized) + " (workflow-generated)");
        context.put("documentationComplete", true);
        return AgentResult.success("Documentation artifacts generated", "API summary, decision entry, and changelog produced from normalized requirement.");
    }
    private String firstLine(String text) { if (text == null) return "N/A"; return text.split("\n")[0].trim(); }
}
