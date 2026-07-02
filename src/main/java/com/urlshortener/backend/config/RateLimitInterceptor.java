package com.urlshortener.backend.config;
import com.urlshortener.backend.exception.RateLimitExceededException;
import com.urlshortener.backend.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {
    private final RateLimitService rateLimitService;
    public RateLimitInterceptor(RateLimitService rateLimitService) { this.rateLimitService = rateLimitService; }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!rateLimitService.isAllowed(request.getRemoteAddr())) throw new RateLimitExceededException();
        return true;
    }
}
