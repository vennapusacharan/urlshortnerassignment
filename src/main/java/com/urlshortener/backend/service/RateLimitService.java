package com.urlshortener.backend.service;
public interface RateLimitService {
    boolean isAllowed(String key);
}
