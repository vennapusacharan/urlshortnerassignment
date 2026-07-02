package com.urlshortener.backend.agentic.core;
public class AgentResult {
    public enum Outcome { SUCCESS, FAILURE, NEEDS_APPROVAL }
    private final Outcome outcome;
    private final String summary;
    private final String rationale;
    private final String errorDetail;

    private AgentResult(Outcome outcome, String summary, String rationale, String errorDetail) {
        this.outcome = outcome; this.summary = summary; this.rationale = rationale; this.errorDetail = errorDetail;
    }
    public static AgentResult success(String summary, String rationale) { return new AgentResult(Outcome.SUCCESS, summary, rationale, null); }
    public static AgentResult failure(String errorDetail) { return new AgentResult(Outcome.FAILURE, null, null, errorDetail); }
    public static AgentResult needsApproval(String summary, String rationale) { return new AgentResult(Outcome.NEEDS_APPROVAL, summary, rationale, null); }
    public Outcome getOutcome() { return outcome; }
    public String getSummary() { return summary; }
    public String getRationale() { return rationale; }
    public String getErrorDetail() { return errorDetail; }
    public boolean isSuccess() { return outcome == Outcome.SUCCESS; }
    public boolean needsApproval() { return outcome == Outcome.NEEDS_APPROVAL; }
}
