package com.bankingsystem;

import java.io.IOException;
import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.filter.OncePerRequestFilter;

/** Local single-instance admission control. Replace with a shared gateway limit before scaling. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
class ApiRateLimitFilter extends OncePerRequestFilter {
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;
    @Value("${aurum.allowed-origin:http://localhost:5173}")
    private String allowedOrigin;
    @Value("${aurum.rate-limit.ip-per-minute:300}")
    private int ipPerMinute = 300;
    ApiRateLimitFilter() { this(Clock.systemUTC()); }
    ApiRateLimitFilter(Clock clock) { this.clock = clock; }

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String category = path.startsWith("/api/v1/nfc/") ? "nfc"
                : path.startsWith("/api/v1/guidance/") ? "guidance"
                : path.startsWith("/api/v1/demo/") ? "demo"
                : path.startsWith("/api/v1/bank/") ? "bank"
                : path.startsWith("/api/v1/finance/") ? "finance" : "workspace";
        int limit = category.equals("guidance") || category.equals("nfc") ? 30 : category.equals("demo") ? 90 : 120;
        String credential = request.getHeader("Authorization");
        String identity = request.getRemoteAddr() + ":" + (credential == null ? "guest" : digest(credential));
        String key = category + ":" + identity;
        long minute = clock.millis() / 60000;
        if (!admit("ip:" + request.getRemoteAddr(), Math.min(1000, Math.max(30, ipPerMinute)), minute, request, response)) return;
        if (!admit(key, limit, minute, request, response)) return;
        chain.doFilter(request, response);
    }

    private boolean admit(String key, int limit, long minute, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        if (windows.size() > 10000) windows.entrySet().removeIf(entry -> entry.getValue().minute < minute);
        if (windows.size() > 10000 && !windows.containsKey(key)) {
            reject(request, response);
            return false;
        }
        Window window = windows.computeIfAbsent(key, ignored -> new Window(minute));
        synchronized (window) {
            if (window.minute != minute) { window.minute = minute; window.count = 0; }
            if (++window.count > limit) {
                reject(request, response);
                return false;
            }
        }
        return true;
    }

    private void reject(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (allowedOrigin != null && allowedOrigin.equals(request.getHeader("Origin"))) {
            response.setHeader("Access-Control-Allow-Origin", allowedOrigin);
            response.addHeader("Vary", "Origin");
        }
        response.setHeader("Retry-After", "60");
        response.sendError(429);
    }

    private String digest(String value) {
        try {
            byte[] bytes = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(bytes);
        } catch (java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static final class Window {
        long minute;
        int count;
        Window(long minute) { this.minute = minute; }
    }
}
