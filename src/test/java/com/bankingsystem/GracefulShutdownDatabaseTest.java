package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;

@EnabledIfEnvironmentVariable(named="AURUM_INTEGRATION_DB", matches="true")
class GracefulShutdownDatabaseTest {
    private static final CountDownLatch entered = new CountDownLatch(1);
    private static final CountDownLatch release = new CountDownLatch(1);

    @Test void activeRequestFinishesDuringGracefulShutdown() throws Exception {
        var context = new SpringApplicationBuilder(BankingSystemApplication.class, BlockingRequest.class)
                .run("--server.port=0", "--server.shutdown=graceful");
        try {
            int port = ((ServletWebServerApplicationContext) context).getWebServer().getPort();
            try (var client = HttpClient.newHttpClient()) {
                var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/system"))
                        .timeout(Duration.ofSeconds(30)).build();
                CompletableFuture<HttpResponse<String>> response = client.sendAsync(request,
                        HttpResponse.BodyHandlers.ofString());
                assertTrue(entered.await(10, TimeUnit.SECONDS));
                CompletableFuture<Void> closing = CompletableFuture.runAsync(context::close);
                Thread.sleep(200);
                release.countDown();
                assertEquals(200, response.get(20, TimeUnit.SECONDS).statusCode());
                closing.get(20, TimeUnit.SECONDS);
            }
        } finally {
            release.countDown();
            context.close();
        }
    }

    @Configuration
    static class BlockingRequest {
        @Bean FilterRegistrationBean<OncePerRequestFilter> activeRequestFilter() {
            var filter = new OncePerRequestFilter() {
                @Override protected void doFilterInternal(HttpServletRequest request,
                        HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
                    if (request.getRequestURI().equals("/api/v1/system")) {
                        entered.countDown();
                        try { if (!release.await(20, TimeUnit.SECONDS)) throw new ServletException("Timed out"); }
                        catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new ServletException(failure); }
                    }
                    chain.doFilter(request, response);
                }
            };
            var bean = new FilterRegistrationBean<OncePerRequestFilter>(filter);
            bean.setOrder(0);
            return bean;
        }
    }
}
