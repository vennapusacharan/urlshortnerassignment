package com.urlshortener.backend.service;
import com.urlshortener.backend.dto.CreateShortUrlRequest;
import com.urlshortener.backend.dto.ShortUrlResponse;
import com.urlshortener.backend.entity.ClickEvent;
import com.urlshortener.backend.entity.ShortUrl;
import com.urlshortener.backend.exception.*;
import com.urlshortener.backend.repository.ClickEventRepository;
import com.urlshortener.backend.repository.ShortUrlRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Random;

@Service
public class ShortUrlService {
    private static final String BASE62 = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int CODE_LENGTH = 6;
    private static final int MAX_COLLISION_RETRIES = 5;

    private final ShortUrlRepository shortUrlRepository;
    private final ClickEventRepository clickEventRepository;
    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    public ShortUrlService(ShortUrlRepository shortUrlRepository, ClickEventRepository clickEventRepository) {
        this.shortUrlRepository = shortUrlRepository; this.clickEventRepository = clickEventRepository;
    }

    @Transactional
    public ShortUrlResponse createShortUrl(CreateShortUrlRequest request) {
        String shortCode;
        boolean isCustomAlias = request.getCustomAlias() != null && !request.getCustomAlias().isBlank();
        if (isCustomAlias) {
            shortCode = request.getCustomAlias().trim();
            if (shortUrlRepository.existsByShortCode(shortCode)) throw new AliasAlreadyExistsException(shortCode);
        } else {
            shortCode = generateUniqueCode();
        }
        LocalDateTime expiresAt = request.getExpiresInDays() != null ? LocalDateTime.now().plusDays(request.getExpiresInDays()) : null;
        ShortUrl entity = new ShortUrl(shortCode, request.getLongUrl(), isCustomAlias, expiresAt);
        shortUrlRepository.save(entity);
        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public String resolveAndRecordClick(String shortCode, String referrer, String userAgent, String rawIp) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode).orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
        if (!shortUrl.isActive()) throw new ShortUrlNotFoundException(shortCode);
        if (shortUrl.isExpired()) throw new ShortUrlExpiredException(shortCode);
        recordClickAsync(shortUrl, referrer, userAgent, rawIp);
        return shortUrl.getLongUrl();
    }

    @Async
    @Transactional
    public void recordClickAsync(ShortUrl shortUrl, String referrer, String userAgent, String rawIp) {
        clickEventRepository.save(new ClickEvent(shortUrl, referrer, userAgent, hashIp(rawIp)));
        shortUrlRepository.incrementClickCount(shortUrl.getShortCode());
    }

    @Transactional
    public void deactivate(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode).orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
        shortUrl.deactivate();
        shortUrlRepository.save(shortUrl);
    }

    @Transactional(readOnly = true)
    public ShortUrlResponse getInfo(String shortCode) {
        return toResponse(shortUrlRepository.findByShortCode(shortCode).orElseThrow(() -> new ShortUrlNotFoundException(shortCode)));
    }

    private String generateUniqueCode() {
        Random random = new Random();
        for (int attempt = 0; attempt < MAX_COLLISION_RETRIES; attempt++) {
            StringBuilder code = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) code.append(BASE62.charAt(random.nextInt(BASE62.length())));
            String candidate = code.toString();
            if (!shortUrlRepository.existsByShortCode(candidate)) return candidate;
        }
        throw new IllegalStateException("Failed to generate unique short code after " + MAX_COLLISION_RETRIES + " attempts");
    }

    private String hashIp(String rawIp) {
        if (rawIp == null) return null;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawIp.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { return null; }
    }

    private ShortUrlResponse toResponse(ShortUrl entity) {
        return new ShortUrlResponse(entity.getShortCode(), baseUrl + "/" + entity.getShortCode(),
            entity.getLongUrl(), entity.getCreatedAt(), entity.getExpiresAt(), entity.isActive());
    }
}
