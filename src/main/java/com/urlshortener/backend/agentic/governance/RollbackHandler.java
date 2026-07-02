package com.urlshortener.backend.agentic.governance;
import com.urlshortener.backend.agentic.audit.AuditLogger;
import com.urlshortener.backend.agentic.core.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class RollbackHandler {
    private static final Logger log = LoggerFactory.getLogger(RollbackHandler.class);
    private final AuditLogger auditLogger;
    public RollbackHandler(AuditLogger auditLogger) { this.auditLogger = auditLogger; }

    public void rollback(List<GraphNode> executedNodes, ExecutionContext context, String reason) {
        log.warn("Workflow {} initiating rollback. Reason: {}", context.getWorkflowId(), reason);
        List<GraphNode> reversed = new ArrayList<>(executedNodes);
        Collections.reverse(reversed);
        for (GraphNode node : reversed) {
            if (node.getAgent().canRollback()) {
                try { node.getAgent().rollback(context); auditLogger.recordRollback(context.getWorkflowId(), node.getName(), reason); }
                catch (Exception e) { auditLogger.recordRollbackFailure(context.getWorkflowId(), node.getName(), e.getMessage()); }
            }
        }
    }
}
