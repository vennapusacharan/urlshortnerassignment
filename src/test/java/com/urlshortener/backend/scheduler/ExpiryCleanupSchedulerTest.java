package com.urlshortener.backend.scheduler;

import com.urlshortener.backend.entity.ShortUrl;
import com.urlshortener.backend.repository.ShortUrlRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExpiryCleanupSchedulerTest {

    @Mock
    private ShortUrlRepository shortUrlRepository;

    @InjectMocks
    private ExpiryCleanupScheduler scheduler;

    @Test
    void deactivateExpiredUrls_withExpiredUrls_deactivatesAll() {
        ShortUrl expired1 = new ShortUrl("abc111", "https://google.com", false,
                LocalDateTime.now().minusHours(1));
        ShortUrl expired2 = new ShortUrl("abc222", "https://github.com", false,
                LocalDateTime.now().minusDays(2));

        when(shortUrlRepository.findExpiredActiveUrls(any(LocalDateTime.class)))
                .thenReturn(List.of(expired1, expired2));

        scheduler.deactivateExpiredUrls();

        assertThat(expired1.isActive()).isFalse();
        assertThat(expired2.isActive()).isFalse();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ShortUrl>> captor = ArgumentCaptor.forClass(List.class);
        verify(shortUrlRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).containsExactlyInAnyOrder(expired1, expired2);
    }

    @Test
    void deactivateExpiredUrls_noExpiredUrls_doesNotCallSaveAll() {
        when(shortUrlRepository.findExpiredActiveUrls(any(LocalDateTime.class)))
                .thenReturn(List.of());

        scheduler.deactivateExpiredUrls();

        verify(shortUrlRepository, never()).saveAll(any());
    }

    @Test
    void deactivateExpiredUrls_singleExpiredUrl_deactivatesIt() {
        ShortUrl expired = new ShortUrl("abc333", "https://example.com", false,
                LocalDateTime.now().minusMinutes(30));

        when(shortUrlRepository.findExpiredActiveUrls(any(LocalDateTime.class)))
                .thenReturn(List.of(expired));

        scheduler.deactivateExpiredUrls();

        assertThat(expired.isActive()).isFalse();
        verify(shortUrlRepository).saveAll(List.of(expired));
    }

    @Test
    void deactivateExpiredUrls_passesCurrentTimeToRepository() {
        // Ensures the scheduler queries with approximately now(), not a stale timestamp
        when(shortUrlRepository.findExpiredActiveUrls(any(LocalDateTime.class)))
                .thenReturn(List.of());

        LocalDateTime before = LocalDateTime.now();
        scheduler.deactivateExpiredUrls();
        LocalDateTime after = LocalDateTime.now();

        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(shortUrlRepository).findExpiredActiveUrls(captor.capture());

        LocalDateTime queried = captor.getValue();
        assertThat(queried).isAfterOrEqualTo(before);
        assertThat(queried).isBeforeOrEqualTo(after);
    }
}
