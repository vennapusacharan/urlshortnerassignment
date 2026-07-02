package com.urlshortener.backend.agentic.governance;
import org.springframework.stereotype.Component;

@Component
public class RetryPolicy {
    private static final int MAX_ATTEMPTS = 3;
    private static final long BASE_BACKOFF_MS = 500L;
    public boolean shouldRetry(String nodeName, int attemptsSoFar) { return attemptsSoFar < MAX_ATTEMPTS; }
    public long backoffMs(int attemptNumber) { return BASE_BACKOFF_MS * (1L << (attemptNumber - 1)); }
    public int maxAttempts() { return MAX_ATTEMPTS; }
}
