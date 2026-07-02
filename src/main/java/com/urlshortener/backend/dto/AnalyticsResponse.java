package com.urlshortener.backend.dto;
import java.time.LocalDateTime;
import java.util.List;

public class AnalyticsResponse {
    private String shortCode;
    private long totalClicks;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private boolean active;
    private List<ClickSummary> recentClicks;

    public AnalyticsResponse() {}
    public AnalyticsResponse(String shortCode, long totalClicks, LocalDateTime createdAt, LocalDateTime expiresAt, boolean active, List<ClickSummary> recentClicks) {
        this.shortCode = shortCode; this.totalClicks = totalClicks; this.createdAt = createdAt;
        this.expiresAt = expiresAt; this.active = active; this.recentClicks = recentClicks;
    }
    public String getShortCode() { return shortCode; }
    public long getTotalClicks() { return totalClicks; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public boolean isActive() { return active; }
    public List<ClickSummary> getRecentClicks() { return recentClicks; }

    public static class ClickSummary {
        private LocalDateTime clickedAt;
        private String referrer;
        public ClickSummary() {}
        public ClickSummary(LocalDateTime clickedAt, String referrer) { this.clickedAt = clickedAt; this.referrer = referrer; }
        public LocalDateTime getClickedAt() { return clickedAt; }
        public String getReferrer() { return referrer; }
    }
}
