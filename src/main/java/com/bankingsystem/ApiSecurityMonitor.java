package com.bankingsystem;

import java.io.IOException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Authentication failures have no verified workspace. Keep them in aggregate operational telemetry. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class ApiSecurityMonitor extends OncePerRequestFilter {
    private final MeterRegistry metrics;
    ApiSecurityMonitor(MeterRegistry metrics){this.metrics=metrics;}
    @Override protected boolean shouldNotFilter(HttpServletRequest r){return !r.getRequestURI().startsWith("/api/");}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws IOException,ServletException {
        try {chain.doFilter(request,response);}
        finally {
            String outcome=switch(response.getStatus()){
                case 401 -> request.getHeader("Authorization")==null?"missing_auth":"token_rejected";
                case 403 -> "access_denied";
                default -> null;
            };
            if(outcome!=null)metrics.counter("aurum.security.denials","outcome",outcome).increment();
        }
    }
}