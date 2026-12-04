package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiRateLimitFilterTest {
    @Test void limitsOneCallerWithoutBlockingAnotherAndRecoversInNextMinute() throws Exception {
        var clock = new AdjustableClock();
        var filter = new ApiRateLimitFilter(clock);
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "allowedOrigin", "http://localhost:5173");
        for (int i = 0; i < 30; i++) assertEquals(200, call(filter, "Bearer user-a"));
        assertEquals(429, call(filter, "Bearer user-a"));
        assertEquals(200, call(filter, "Bearer user-b"));
        clock.advanceMinute();
        assertEquals(200, call(filter, "Bearer user-a"));
    }

    private int call(ApiRateLimitFilter filter, String authorization) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/guidance/events");
        request.addHeader("Authorization", authorization);
        request.addHeader("Origin", "http://localhost:5173");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, mock(jakarta.servlet.FilterChain.class));
        return response.getStatus();
    }

    @Test void rotatingCredentialsCannotEvadeIpLimitAndCorsIsPreserved() throws Exception {
        var filter = new ApiRateLimitFilter(new AdjustableClock());
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "allowedOrigin", "http://localhost:5173");
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "ipPerMinute", 30);
        for (int i = 0; i < 30; i++) assertEquals(200, call(filter, "Bearer rotated-" + i));
        var request = new MockHttpServletRequest("GET", "/api/v1/demo/operations");
        request.addHeader("Authorization", "Bearer another");
        request.addHeader("Origin", "http://localhost:5173");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, mock(jakarta.servlet.FilterChain.class));
        assertEquals(429, response.getStatus());
        assertEquals("60", response.getHeader("Retry-After"));
        assertEquals("http://localhost:5173", response.getHeader("Access-Control-Allow-Origin"));
    }

    private static final class AdjustableClock extends Clock {
        private Instant now = Instant.parse("2026-12-02T00:00:00Z");
        void advanceMinute() { now = now.plusSeconds(60); }
        @Override public Instant instant() { return now; }
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
    }
}
