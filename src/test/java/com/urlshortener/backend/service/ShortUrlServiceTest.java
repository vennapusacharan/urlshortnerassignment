package com.urlshortener.backend.service;

import com.urlshortener.backend.dto.CreateShortUrlRequest;
import com.urlshortener.backend.dto.ShortUrlResponse;
import com.urlshortener.backend.entity.ShortUrl;
import com.urlshortener.backend.exception.AliasAlreadyExistsException;
import com.urlshortener.backend.exception.ShortUrlExpiredException;
import com.urlshortener.backend.exception.ShortUrlNotFoundException;
import com.urlshortener.backend.repository.ClickEventRepository;
import com.urlshortener.backend.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShortUrlServiceTest {

    @Mock
    private ShortUrlRepository shortUrlRepository;

    @Mock
    private ClickEventRepository clickEventRepository;

    @InjectMocks
    private ShortUrlService shortUrlService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(shortUrlService, "baseUrl", "http://localhost:8080");
    }

    // ── createShortUrl ──────────────────────────────────────────────────────────

    @Test
    void createShortUrl_validRequest_returnsResponse() {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://google.com");

        when(shortUrlRepository.existsByShortCode(anyString())).thenReturn(false);
        when(shortUrlRepository.save(any(ShortUrl.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ShortUrlResponse response = shortUrlService.createShortUrl(request);

        assertThat(response.getLongUrl()).isEqualTo("https://google.com");
        assertThat(response.getShortCode()).hasSize(6);
        assertThat(response.getShortUrl()).startsWith("http://localhost:8080/");
        assertThat(response.getExpiresAt()).isNull();
    }

    @Test
    void createShortUrl_withExpiresInDays_setsExpiresAt() {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://google.com");
        request.setExpiresInDays(7);

        when(shortUrlRepository.existsByShortCode(anyString())).thenReturn(false);
        when(shortUrlRepository.save(any(ShortUrl.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ShortUrlResponse response = shortUrlService.createShortUrl(request);

        assertThat(response.getExpiresAt()).isNotNull();
        assertThat(response.getExpiresAt()).isAfter(LocalDateTime.now().plusDays(6));
        assertThat(response.getExpiresAt()).isBefore(LocalDateTime.now().plusDays(8));
    }

    @Test
    void createShortUrl_withCustomAlias_usesAlias() {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://google.com");
        request.setCustomAlias("myalias");

        when(shortUrlRepository.existsByShortCode("myalias")).thenReturn(false);
        when(shortUrlRepository.save(any(ShortUrl.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ShortUrlResponse response = shortUrlService.createShortUrl(request);

        assertThat(response.getShortCode()).isEqualTo("myalias");
        assertThat(response.getShortUrl()).isEqualTo("http://localhost:8080/myalias");
    }

    @Test
    void createShortUrl_customAliasAlreadyTaken_throwsAliasAlreadyExistsException() {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://google.com");
        request.setCustomAlias("taken");

        when(shortUrlRepository.existsByShortCode("taken")).thenReturn(true);

        assertThatThrownBy(() -> shortUrlService.createShortUrl(request))
                .isInstanceOf(AliasAlreadyExistsException.class)
                .hasMessageContaining("taken");
    }

    @Test
    void createShortUrl_codeCollision_retriesUntilUnique() {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://google.com");

        // First 2 attempts collide, 3rd is unique
        when(shortUrlRepository.existsByShortCode(anyString()))
                .thenReturn(true, true, false);
        when(shortUrlRepository.save(any(ShortUrl.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ShortUrlResponse response = shortUrlService.createShortUrl(request);

        assertThat(response.getShortCode()).isNotNull();
        verify(shortUrlRepository, times(3)).existsByShortCode(anyString());
    }

    // ── resolveAndRecordClick ───────────────────────────────────────────────────

    @Test
    void resolveAndRecordClick_activeValidUrl_returnsLongUrl() {
        ShortUrl shortUrl = new ShortUrl("abc123", "https://google.com", false, null);
        when(shortUrlRepository.findByShortCode("abc123")).thenReturn(Optional.of(shortUrl));

        String result = shortUrlService.resolveAndRecordClick(
                "abc123", "https://referrer.com", "Mozilla/5.0", "127.0.0.1");

        assertThat(result).isEqualTo("https://google.com");
    }

    @Test
    void resolveAndRecordClick_unknownCode_throwsNotFoundException() {
        when(shortUrlRepository.findByShortCode("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                shortUrlService.resolveAndRecordClick("unknown", null, null, null))
                .isInstanceOf(ShortUrlNotFoundException.class);
    }

    @Test
    void resolveAndRecordClick_inactiveUrl_throwsNotFoundException() {
        ShortUrl shortUrl = new ShortUrl("inactive", "https://google.com", false, null);
        shortUrl.deactivate();
        when(shortUrlRepository.findByShortCode("inactive")).thenReturn(Optional.of(shortUrl));

        assertThatThrownBy(() ->
                shortUrlService.resolveAndRecordClick("inactive", null, null, null))
                .isInstanceOf(ShortUrlNotFoundException.class);
    }

    @Test
    void resolveAndRecordClick_expiredUrl_throwsExpiredException() {
        ShortUrl shortUrl = new ShortUrl(
                "expired", "https://google.com", false,
                LocalDateTime.now().minusMinutes(1));
        when(shortUrlRepository.findByShortCode("expired")).thenReturn(Optional.of(shortUrl));

        assertThatThrownBy(() ->
                shortUrlService.resolveAndRecordClick("expired", null, null, null))
                .isInstanceOf(ShortUrlExpiredException.class);
    }

    @Test
    void resolveAndRecordClick_notYetExpiredUrl_returnsLongUrl() {
        ShortUrl shortUrl = new ShortUrl(
                "future", "https://google.com", false,
                LocalDateTime.now().plusDays(1));
        when(shortUrlRepository.findByShortCode("future")).thenReturn(Optional.of(shortUrl));

        String result = shortUrlService.resolveAndRecordClick(
                "future", null, null, "127.0.0.1");

        assertThat(result).isEqualTo("https://google.com");
    }

    // ── deactivate ──────────────────────────────────────────────────────────────

    @Test
    void deactivate_existingUrl_setsInactive() {
        ShortUrl shortUrl = new ShortUrl("abc123", "https://google.com", false, null);
        when(shortUrlRepository.findByShortCode("abc123")).thenReturn(Optional.of(shortUrl));
        when(shortUrlRepository.save(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        shortUrlService.deactivate("abc123");

        assertThat(shortUrl.isActive()).isFalse();
        verify(shortUrlRepository).save(shortUrl);
    }

    @Test
    void deactivate_unknownCode_throwsNotFoundException() {
        when(shortUrlRepository.findByShortCode("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shortUrlService.deactivate("unknown"))
                .isInstanceOf(ShortUrlNotFoundException.class);
    }

    // ── ShortUrl.isExpired() ────────────────────────────────────────────────────

    @Test
    void shortUrl_isExpired_nullExpiresAt_returnsFalse() {
        ShortUrl shortUrl = new ShortUrl("x", "https://x.com", false, null);
        assertThat(shortUrl.isExpired()).isFalse();
    }

    @Test
    void shortUrl_isExpired_futureExpiresAt_returnsFalse() {
        ShortUrl shortUrl = new ShortUrl("x", "https://x.com", false,
                LocalDateTime.now().plusDays(1));
        assertThat(shortUrl.isExpired()).isFalse();
    }

    @Test
    void shortUrl_isExpired_pastExpiresAt_returnsTrue() {
        ShortUrl shortUrl = new ShortUrl("x", "https://x.com", false,
                LocalDateTime.now().minusSeconds(1));
        assertThat(shortUrl.isExpired()).isTrue();
    }
}
