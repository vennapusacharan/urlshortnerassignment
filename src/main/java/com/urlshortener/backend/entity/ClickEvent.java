package com.urlshortener.backend.entity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "click_events")
public class ClickEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "short_url_id", nullable = false)
    private ShortUrl shortUrl;
    @Column(name = "clicked_at", nullable = false)
    private LocalDateTime clickedAt = LocalDateTime.now();
    @Column(name = "referrer", length = 500)
    private String referrer;
    @Column(name = "user_agent", length = 500)
    private String userAgent;
    @Column(name = "ip_hash", length = 64)
    private String ipHash;

    protected ClickEvent() {}
    public ClickEvent(ShortUrl shortUrl, String referrer, String userAgent, String ipHash) {
        this.shortUrl = shortUrl; this.referrer = referrer;
        this.userAgent = userAgent; this.ipHash = ipHash;
    }
    public Long getId() { return id; }
    public ShortUrl getShortUrl() { return shortUrl; }
    public LocalDateTime getClickedAt() { return clickedAt; }
    public String getReferrer() { return referrer; }
    public String getUserAgent() { return userAgent; }
    public String getIpHash() { return ipHash; }
}
