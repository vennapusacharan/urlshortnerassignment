package com.urlshortener.backend.service;
import com.urlshortener.backend.dto.AnalyticsResponse;
import com.urlshortener.backend.entity.ShortUrl;
import com.urlshortener.backend.exception.ShortUrlNotFoundException;
import com.urlshortener.backend.repository.ClickEventRepository;
import com.urlshortener.backend.repository.ShortUrlRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {
    private static final int RECENT_CLICKS_LIMIT = 10;
    private final ShortUrlRepository shortUrlRepository;
    private final ClickEventRepository clickEventRepository;

    public AnalyticsService(ShortUrlRepository shortUrlRepository, ClickEventRepository clickEventRepository) {
        this.shortUrlRepository = shortUrlRepository; this.clickEventRepository = clickEventRepository;
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse getAnalytics(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode).orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
        var recentClicks = clickEventRepository.findByShortUrlIdOrderByClickedAtDesc(shortUrl.getId(), PageRequest.of(0, RECENT_CLICKS_LIMIT));
        var summaries = recentClicks.stream().map(e -> new AnalyticsResponse.ClickSummary(e.getClickedAt(), e.getReferrer())).collect(Collectors.toList());
        return new AnalyticsResponse(shortUrl.getShortCode(), shortUrl.getClickCount(), shortUrl.getCreatedAt(), shortUrl.getExpiresAt(), shortUrl.isActive(), summaries);
    }
}
