package com.urlshortener.backend.entity;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "short_urls")
public class ShortUrl {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "short_code", nullable = false, unique = true, length = 10)
    private String shortCode;
    @Column(name = "long_url", nullable = false, columnDefinition = "TEXT")
    private String longUrl;
    @Column(name = "custom_alias", nullable = false)
    private boolean customAlias = false;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;
    @Column(name = "is_active", nullable = false)
    private boolean active = true;
    @Column(name = "created_by", length = 100)
    private String createdBy;
    @Column(name = "click_count", nullable = false)
    private long clickCount = 0L;
    @OneToMany(mappedBy = "shortUrl", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private List<ClickEvent> clickEvents = new ArrayList<>();

    protected ShortUrl() {}
    public ShortUrl(String shortCode, String longUrl, boolean customAlias, LocalDateTime expiresAt) {
        this.shortCode = shortCode; this.longUrl = longUrl;
        this.customAlias = customAlias; this.expiresAt = expiresAt;
    }
    public boolean isExpired() { return expiresAt != null && LocalDateTime.now().isAfter(expiresAt); }
    public void incrementClickCount() { this.clickCount++; }
    public void deactivate() { this.active = false; }
    public Long getId() { return id; }
    public String getShortCode() { return shortCode; }
    public String getLongUrl() { return longUrl; }
    public boolean isCustomAlias() { return customAlias; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public boolean isActive() { return active; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public long getClickCount() { return clickCount; }
    public List<ClickEvent> getClickEvents() { return clickEvents; }
}
