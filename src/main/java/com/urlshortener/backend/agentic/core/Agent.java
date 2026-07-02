package com.urlshortener.backend.agentic.core;
public interface Agent {
    String getName();
    AgentResult execute(ExecutionContext context);
    default boolean canRollback() { return false; }
    default void rollback(ExecutionContext context) {}
}
