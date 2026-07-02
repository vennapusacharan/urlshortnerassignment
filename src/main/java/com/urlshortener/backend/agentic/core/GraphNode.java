package com.urlshortener.backend.agentic.core;
import java.util.*;

public class GraphNode {
    private final String name;
    private final Agent agent;
    private final List<String> dependsOn = new ArrayList<>();
    private final boolean requiresApprovalGate;

    public GraphNode(Agent agent, boolean requiresApprovalGate, String... dependsOn) {
        this.name = agent.getName(); this.agent = agent; this.requiresApprovalGate = requiresApprovalGate;
        for (String dep : dependsOn) this.dependsOn.add(dep);
    }
    public String getName() { return name; }
    public Agent getAgent() { return agent; }
    public List<String> getDependsOn() { return dependsOn; }
    public boolean requiresApprovalGate() { return requiresApprovalGate; }
}
