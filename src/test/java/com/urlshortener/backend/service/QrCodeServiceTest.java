package com.urlshortener.backend.service;

import com.urlshortener.backend.entity.ShortUrl;
import com.urlshortener.backend.exception.ShortUrlExpiredException;
import com.urlshortener.backend.exception.ShortUrlNotFoundException;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QrCodeServiceTest {

    @Mock
    private ShortUrlRepository shortUrlRepository;

    @InjectMocks
    private QrCodeService qrCodeService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(qrCodeService, "baseUrl", "http://localhost:8080");
    }

    @Test
    void generateQrCode_validShortCode_returnsPngBytes() {
        ShortUrl shortUrl = new ShortUrl("abc123", "https://google.com", false, null);
        when(shortUrlRepository.findByShortCode("abc123")).thenReturn(Optional.of(shortUrl));

        byte[] result = qrCodeService.generateQrCode("abc123");

        assertThat(result).isNotNull();
        assertThat(result.length).isGreaterThan(0);
        // PNG magic bytes: 0x89 0x50 0x4E 0x47
        assertThat(result[0]).isEqualTo((byte) 0x89);
        assertThat(result[1]).isEqualTo((byte) 0x50);
        assertThat(result[2]).isEqualTo((byte) 0x4E);
        assertThat(result[3]).isEqualTo((byte) 0x47);
    }

    @Test
    void generateQrCode_unknownShortCode_throwsNotFoundException() {
        when(shortUrlRepository.findByShortCode("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> qrCodeService.generateQrCode("unknown"))
                .isInstanceOf(ShortUrlNotFoundException.class);
    }

    @Test
    void generateQrCode_expiredUrl_throwsExpiredException() {
        ShortUrl shortUrl = new ShortUrl(
                "expired", "https://google.com", false,
                LocalDateTime.now().minusDays(1) // already expired
        );
        when(shortUrlRepository.findByShortCode("expired")).thenReturn(Optional.of(shortUrl));

        assertThatThrownBy(() -> qrCodeService.generateQrCode("expired"))
                .isInstanceOf(ShortUrlExpiredException.class);
    }

    @Test
    void generateQrCode_inactiveUrl_throwsNotFoundException() {
        ShortUrl shortUrl = new ShortUrl("inactive", "https://google.com", false, null);
        shortUrl.deactivate();
        when(shortUrlRepository.findByShortCode("inactive")).thenReturn(Optional.of(shortUrl));

        assertThatThrownBy(() -> qrCodeService.generateQrCode("inactive"))
                .isInstanceOf(ShortUrlNotFoundException.class);
    }
}
