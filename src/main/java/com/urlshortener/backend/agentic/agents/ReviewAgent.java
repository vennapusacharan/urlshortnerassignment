package com.urlshortener.backend.agentic.agents;
import com.urlshortener.backend.agentic.core.*;
import org.springframework.stereotype.Component;

@Component
public class ReviewAgent implements Agent {
    @Override public String getName() { return "ReviewAgent"; }
    @Override
    public AgentResult execute(ExecutionContext context) {
        if (!Boolean.TRUE.equals(context.get("testingPassed"))) return AgentResult.failure("Testing gate not passed.");
        if (!Boolean.TRUE.equals(context.get("documentationComplete"))) return AgentResult.failure("Documentation not complete.");
        String checklist = "PRE-RELEASE CHECKLIST\n" +
            "[ ] Unit tests green\n[ ] Integration tests green\n[ ] Security scan clean\n" +
            "[ ] API documentation updated\n[ ] EngineeringDecisions.md updated\n[ ] Changelog entry present\n" +
            "Commit: " + context.getString("implementationCommit");
        context.put("preReleaseChecklist", checklist);
        context.put("reviewReady", true);
        return AgentResult.needsApproval("Pre-release checklist prepared. Awaiting human sign-off.",
            "All automated gates passed. Human review required per governance policy before release.");
    }
}
