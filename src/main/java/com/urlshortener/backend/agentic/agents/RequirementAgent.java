package com.urlshortener.backend.agentic.agents;
import com.urlshortener.backend.agentic.core.*;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class RequirementAgent implements Agent {
    private static final List<AmbiguityRule> RULES = List.of(
        new AmbiguityRule("expir","Expiry semantics unclear","Requirement mentions expiry but does not specify: default duration, configurability, HTTP status (410 vs 404), and whether expired URLs can be reactivated."),
        new AmbiguityRule("analytics","Analytics scope unclear","Requirement mentions analytics but does not specify: which metrics, retention period, and access control."),
        new AmbiguityRule("custom","Custom alias constraints unclear","Requirement mentions custom aliases but does not specify: allowed characters, min/max length, conflict handling, and case sensitivity."),
        new AmbiguityRule("qr","QR code format unspecified","Requirement mentions QR codes but does not specify: image format (PNG/SVG), size, error correction level, and storage vs on-demand."),
        new AmbiguityRule("rate","Rate limiting scope unclear","Requirement mentions rate limiting but does not specify: limit threshold, window, scope (per-IP vs per-user), and behavior when exceeded.")
    );

    @Override public String getName() { return "RequirementAgent"; }

    @Override
    public AgentResult execute(ExecutionContext context) {
        String raw = context.getRequirementText();
        if (raw == null || raw.isBlank()) return AgentResult.failure("Requirement text is empty — cannot proceed.");
        List<String> ambiguities = new ArrayList<>();
        List<String> clarifications = new ArrayList<>();
        String lower = raw.toLowerCase();
        for (AmbiguityRule rule : RULES) {
            if (lower.contains(rule.keyword())) { ambiguities.add(rule.title()); clarifications.add(rule.detail()); }
        }
        String normalized = buildNormalized(raw, ambiguities);
        context.put("normalizedRequirement", normalized);
        context.put("ambiguities", ambiguities);
        context.put("clarifications", clarifications);
        context.put("requirementAnalyzed", true);
        String rationale = ambiguities.isEmpty() ? "Requirement is unambiguous. Proceeding to planning."
            : "Found " + ambiguities.size() + " ambiguit(ies): " + String.join(", ", ambiguities) + ". Defaults applied per EngineeringDecisions.md.";
        return AgentResult.success("Requirement analyzed. Ambiguities: " + ambiguities.size(), rationale);
    }

    private String buildNormalized(String raw, List<String> ambiguities) {
        StringBuilder sb = new StringBuilder("REQUIREMENT (normalized):\n").append(raw.trim());
        if (!ambiguities.isEmpty()) { sb.append("\n\nAMBIGUITIES IDENTIFIED (resolved with defaults):"); for (String a : ambiguities) sb.append("\n  - ").append(a); }
        return sb.toString();
    }
    private record AmbiguityRule(String keyword, String title, String detail) {}
}
