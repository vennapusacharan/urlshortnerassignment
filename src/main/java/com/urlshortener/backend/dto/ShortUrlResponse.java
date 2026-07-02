package com.urlshortener.backend.dto;
import java.time.LocalDateTime;

public class ShortUrlResponse {
    private String shortCode;
    private String shortUrl;
    private String longUrl;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private boolean active;

    public ShortUrlResponse() {}
    public ShortUrlResponse(String shortCode, String shortUrl, String longUrl, LocalDateTime createdAt, LocalDateTime expiresAt, boolean active) {
        this.shortCode = shortCode; this.shortUrl = shortUrl; this.longUrl = longUrl;
        this.createdAt = createdAt; this.expiresAt = expiresAt; this.active = active;
    }
    public String getShortCode() { return shortCode; }
    public String getShortUrl() { return shortUrl; }
    public String getLongUrl() { return longUrl; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public boolean isActive() { return active; }
}
