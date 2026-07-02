package com.urlshortener.backend.agentic.core;
import com.urlshortener.backend.agentic.agents.*;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class ExecutionGraph {
    private final RequirementAgent requirementAgent;
    private final PlanningAgent planningAgent;
    private final CodingAgent codingAgent;
    private final TestingAgent testingAgent;
    private final DocumentationAgent documentationAgent;
    private final ReviewAgent reviewAgent;

    public ExecutionGraph(RequirementAgent requirementAgent, PlanningAgent planningAgent,
            CodingAgent codingAgent, TestingAgent testingAgent,
            DocumentationAgent documentationAgent, ReviewAgent reviewAgent) {
        this.requirementAgent = requirementAgent; this.planningAgent = planningAgent;
        this.codingAgent = codingAgent; this.testingAgent = testingAgent;
        this.documentationAgent = documentationAgent; this.reviewAgent = reviewAgent;
    }

    public List<GraphNode> buildGraph() {
        List<GraphNode> nodes = new ArrayList<>();
        nodes.add(new GraphNode(requirementAgent, false));
        nodes.add(new GraphNode(planningAgent, false, "RequirementAgent"));
        nodes.add(new GraphNode(codingAgent, false, "PlanningAgent"));
        nodes.add(new GraphNode(testingAgent, false, "CodingAgent"));
        nodes.add(new GraphNode(documentationAgent, false, "CodingAgent"));
        nodes.add(new GraphNode(reviewAgent, true, "TestingAgent", "DocumentationAgent"));
        return nodes;
    }
}
