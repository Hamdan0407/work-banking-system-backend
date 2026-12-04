package com.bankingsystem;

import java.time.*;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
class SensitiveActionPolicy implements WebMvcConfigurer {
    public void addInterceptors(InterceptorRegistry registry){
        registry.addInterceptor(new HandlerInterceptor(){
            public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler) throws java.io.IOException {
                if(!java.util.Set.of("POST","PATCH").contains(request.getMethod()))return true;
                var auth=SecurityContextHolder.getContext().getAuthentication();
                if(auth instanceof JwtAuthenticationToken token){
                    Instant at=token.getToken().getClaimAsInstant("auth_time");
                    if(at!=null&&!at.isBefore(Instant.now().minusSeconds(900)))return true;
                }
                response.setStatus(403);response.setContentType("application/json");
                response.getWriter().write("{\"code\":\"RECENT_SIGN_IN_REQUIRED\"}");return false;
            }
        }).addPathPatterns("/api/v1/demo/operations/*/confirm","/api/v1/demo/cards/*","/api/v1/preferences");
    }
}