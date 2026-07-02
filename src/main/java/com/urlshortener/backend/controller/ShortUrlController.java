package com.urlshortener.backend.controller;
import com.urlshortener.backend.dto.CreateShortUrlRequest;
import com.urlshortener.backend.dto.ShortUrlResponse;
import com.urlshortener.backend.service.ShortUrlService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/urls")
public class ShortUrlController {
    private final ShortUrlService shortUrlService;
    public ShortUrlController(ShortUrlService shortUrlService) { this.shortUrlService = shortUrlService; }

    @PostMapping
    public ResponseEntity<ShortUrlResponse> createShortUrl(@Valid @RequestBody CreateShortUrlRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(shortUrlService.createShortUrl(request));
    }
    @DeleteMapping("/{shortCode}")
    public ResponseEntity<Void> deactivate(@PathVariable String shortCode) {
        shortUrlService.deactivate(shortCode); return ResponseEntity.noContent().build();
    }
    @GetMapping("/{shortCode}/info")
    public ResponseEntity<ShortUrlResponse> getInfo(@PathVariable String shortCode) {
        return ResponseEntity.ok(shortUrlService.getInfo(shortCode));
    }
}
