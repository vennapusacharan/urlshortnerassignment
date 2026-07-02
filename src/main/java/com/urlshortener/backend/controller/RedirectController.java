package com.urlshortener.backend.controller;
import com.urlshortener.backend.service.ShortUrlService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class RedirectController {
    private final ShortUrlService shortUrlService;
    public RedirectController(ShortUrlService shortUrlService) { this.shortUrlService = shortUrlService; }

    @GetMapping("/{shortCode}")
    public ResponseEntity<Void> redirect(@PathVariable String shortCode, HttpServletRequest request) {
        String longUrl = shortUrlService.resolveAndRecordClick(shortCode,
            request.getHeader("Referer"), request.getHeader("User-Agent"), request.getRemoteAddr());
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.LOCATION, longUrl);
        return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }
}
