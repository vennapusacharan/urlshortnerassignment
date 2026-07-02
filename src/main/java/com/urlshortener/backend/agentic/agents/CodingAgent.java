package com.urlshortener.backend.agentic.agents;
import com.urlshortener.backend.agentic.core.*;
import org.springframework.stereotype.Component;

@Component
public class CodingAgent implements Agent {
    @Override public String getName() { return "CodingAgent"; }
    @Override
    public AgentResult execute(ExecutionContext context) {
        if (!Boolean.TRUE.equals(context.get("planningComplete"))) return AgentResult.failure("PlanningAgent did not complete.");
        String commitRef = context.getString("commitRef") != null ? context.getString("commitRef") : "PLACEHOLDER — engineer provides commit SHA on resume";
        String filesChanged = context.getString("filesChanged") != null ? context.getString("filesChanged") : "See task plan for impacted modules";
        context.put("implementationCommit", commitRef);
        context.put("implementationFiles", filesChanged);
        context.put("implementationComplete", true);
        return AgentResult.success("Implementation recorded. Commit: " + commitRef,
            "Engineer (with AI assistance) completed implementation per task plan. Commit reference recorded for audit lineage.");
    }
    @Override public boolean canRollback() { return true; }
    @Override public void rollback(ExecutionContext context) { context.put("implementationComplete", false); context.put("implementationRolledBack", true); }
}
