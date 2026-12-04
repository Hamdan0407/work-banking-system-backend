package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;

class LocalFirebaseEmulatorJwtDecoderTest {
    private final LocalFirebaseEmulatorJwtDecoder decoder =
            new LocalFirebaseEmulatorJwtDecoder("http://127.0.0.1:1", "local-test-project");

    @Test void rejectsMalformedExpiredAndUnavailableEmulatorSessions() {
        assertThrows(BadJwtException.class, () -> decoder.decode("malformed"));
        assertThrows(BadJwtException.class, () -> decoder.decode(token(Instant.now().minusSeconds(1))));
        assertThrows(BadJwtException.class, () -> decoder.decode(token(Instant.now().plusSeconds(300))));
    }

    private String token(Instant expiry) {
        String payload = "{\"sub\":\"uid\",\"aud\":\"local-test-project\","
                + "\"iss\":\"https://securetoken.google.com/local-test-project\","
                + "\"iat\":" + Instant.now().minusSeconds(10).getEpochSecond() + ","
                + "\"exp\":" + expiry.getEpochSecond() + ",\"email_verified\":true}";
        return "header." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".signature";
    }
}
