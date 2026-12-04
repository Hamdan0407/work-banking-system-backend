package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class FirebaseClaimsTest {
    private static final String PROJECT = "aurum-banking-project";

    private Jwt token(String audience, boolean verified, Instant authTime) {
        return Jwt.withTokenValue("test")
                .header("alg", "RS256")
                .issuer("https://securetoken.google.com/" + PROJECT)
                .subject("firebase-user")
                .audience(java.util.List.of(audience))
                .issuedAt(Instant.now().minusSeconds(60))
                .expiresAt(Instant.now().plusSeconds(600))
                .claim("auth_time", authTime.getEpochSecond())
                .claim("email_verified", verified)
                .build();
    }

    @Test void acceptsVerifiedIdentityForThisProject() {
        assertFalse(SecurityConfig.firebaseClaims(PROJECT)
                .validate(token(PROJECT, true, Instant.now().minusSeconds(60))).hasErrors());
    }

    @Test void rejectsWrongAudienceUnverifiedEmailAndFutureAuthTime() {
        assertTrue(SecurityConfig.firebaseClaims(PROJECT)
                .validate(token("another-project", true, Instant.now().minusSeconds(60))).hasErrors());
        assertTrue(SecurityConfig.firebaseClaims(PROJECT)
                .validate(token(PROJECT, false, Instant.now().minusSeconds(60))).hasErrors());
        assertTrue(SecurityConfig.firebaseClaims(PROJECT)
                .validate(token(PROJECT, true, Instant.now().plusSeconds(600))).hasErrors());
    }
}
