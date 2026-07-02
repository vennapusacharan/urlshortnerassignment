package com.urlshortener.backend.service;

import com.urlshortener.backend.dto.AnalyticsResponse;
import com.urlshortener.backend.entity.ClickEvent;
import com.urlshortener.backend.entity.ShortUrl;
import com.urlshortener.backend.exception.ShortUrlNotFoundException;
import com.urlshortener.backend.repository.ClickEventRepository;
import com.urlshortener.backend.repository.ShortUrlRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock
    private ShortUrlRepository shortUrlRepository;

    @Mock
    private ClickEventRepository clickEventRepository;

    @InjectMocks
    private AnalyticsService analyticsService;

    @Test
    void getAnalytics_validShortCode_returnsCorrectSummary() {
        ShortUrl shortUrl = new ShortUrl("abc123", "https://google.com", false, null);
        shortUrl.incrementClickCount();
        shortUrl.incrementClickCount();

        ClickEvent click1 = new ClickEvent(shortUrl, "https://twitter.com", "Mozilla/5.0", "hash1");
        ClickEvent click2 = new ClickEvent(shortUrl, "https://google.com", "Chrome/100", "hash2");

        when(shortUrlRepository.findByShortCode("abc123")).thenReturn(Optional.of(shortUrl));
        when(clickEventRepository.findByShortUrlIdOrderByClickedAtDesc(
                any(), any(PageRequest.class)))
                .thenReturn(List.of(click1, click2));

        AnalyticsResponse response = analyticsService.getAnalytics("abc123");

        assertThat(response.getShortCode()).isEqualTo("abc123");
        assertThat(response.getTotalClicks()).isEqualTo(2L);
        assertThat(response.isActive()).isTrue();
        assertThat(response.getRecentClicks()).hasSize(2);
        assertThat(response.getRecentClicks().get(0).getReferrer()).isEqualTo("https://twitter.com");
    }

    @Test
    void getAnalytics_noClicks_returnsEmptyRecentClicks() {
        ShortUrl shortUrl = new ShortUrl("abc123", "https://google.com", false, null);

        when(shortUrlRepository.findByShortCode("abc123")).thenReturn(Optional.of(shortUrl));
        when(clickEventRepository.findByShortUrlIdOrderByClickedAtDesc(
                any(), any(PageRequest.class)))
                .thenReturn(List.of());

        AnalyticsResponse response = analyticsService.getAnalytics("abc123");

        assertThat(response.getTotalClicks()).isEqualTo(0L);
        assertThat(response.getRecentClicks()).isEmpty();
    }

    @Test
    void getAnalytics_unknownShortCode_throwsNotFoundException() {
        when(shortUrlRepository.findByShortCode("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> analyticsService.getAnalytics("unknown"))
                .isInstanceOf(ShortUrlNotFoundException.class);
    }

    @Test
    void getAnalytics_expiredUrl_stillReturnsAnalytics() {
        // Analytics are available even for expired URLs — click history preserved
        ShortUrl shortUrl = new ShortUrl(
                "expired", "https://google.com", false,
                LocalDateTime.now().minusDays(1));

        when(shortUrlRepository.findByShortCode("expired")).thenReturn(Optional.of(shortUrl));
        when(clickEventRepository.findByShortUrlIdOrderByClickedAtDesc(
                any(), any(PageRequest.class)))
                .thenReturn(List.of());

        AnalyticsResponse response = analyticsService.getAnalytics("expired");

        // Key assertion: analytics endpoint does NOT throw 410 — data is still readable
        assertThat(response.getShortCode()).isEqualTo("expired");
        assertThat(response.getExpiresAt()).isNotNull();
    }

    @Test
    void getAnalytics_inactiveUrl_stillReturnsAnalytics() {
        ShortUrl shortUrl = new ShortUrl("inactive", "https://google.com", false, null);
        shortUrl.deactivate();
        shortUrl.incrementClickCount();

        when(shortUrlRepository.findByShortCode("inactive")).thenReturn(Optional.of(shortUrl));
        when(clickEventRepository.findByShortUrlIdOrderByClickedAtDesc(
                any(), any(PageRequest.class)))
                .thenReturn(List.of());

        AnalyticsResponse response = analyticsService.getAnalytics("inactive");

        assertThat(response.isActive()).isFalse();
        assertThat(response.getTotalClicks()).isEqualTo(1L);
    }
}
