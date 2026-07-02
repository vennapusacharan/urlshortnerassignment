package com.urlshortener.backend.service;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class InMemoryRateLimitService implements RateLimitService {
    private static final int MAX_REQUESTS = 20;
    private static final long WINDOW_MS = 60_000L;
    private final Map<String, Deque<Long>> requestLog = new ConcurrentHashMap<>();

    @Override
    public synchronized boolean isAllowed(String key) {
        long now = Instant.now().toEpochMilli();
        long windowStart = now - WINDOW_MS;
        Deque<Long> timestamps = requestLog.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!timestamps.isEmpty() && timestamps.peekFirst() < windowStart) timestamps.pollFirst();
        if (timestamps.size() >= MAX_REQUESTS) return false;
        timestamps.addLast(now);
        return true;
    }
}
