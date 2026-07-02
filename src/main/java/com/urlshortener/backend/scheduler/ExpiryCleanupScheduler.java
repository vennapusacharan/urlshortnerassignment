package com.urlshortener.backend.scheduler;
import com.urlshortener.backend.entity.ShortUrl;
import com.urlshortener.backend.repository.ShortUrlRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class ExpiryCleanupScheduler {
    private static final Logger log = LoggerFactory.getLogger(ExpiryCleanupScheduler.class);
    private final ShortUrlRepository shortUrlRepository;
    public ExpiryCleanupScheduler(ShortUrlRepository shortUrlRepository) { this.shortUrlRepository = shortUrlRepository; }

    @Scheduled(fixedDelayString = "${app.scheduler.expiry-cleanup-delay-ms:900000}")
    @Transactional
    public void deactivateExpiredUrls() {
        List<ShortUrl> expired = shortUrlRepository.findExpiredActiveUrls(LocalDateTime.now());
        if (expired.isEmpty()) return;
        log.info("Expiry cleanup: deactivating {} expired URLs", expired.size());
        expired.forEach(ShortUrl::deactivate);
        shortUrlRepository.saveAll(expired);
        log.info("Expiry cleanup: done");
    }
}
