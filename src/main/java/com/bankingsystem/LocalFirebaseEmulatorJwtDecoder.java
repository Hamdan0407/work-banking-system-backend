package com.bankingsystem;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

/** Local Auth Emulator only; never configured for production. */
final class LocalFirebaseEmulatorJwtDecoder implements JwtDecoder {
    private final RestClient client;
    private final ObjectMapper mapper = new ObjectMapper();
    private final String projectId;
    LocalFirebaseEmulatorJwtDecoder(String url, String projectId) {
        var transport = new SimpleClientHttpRequestFactory();
        transport.setConnectTimeout(3000);
        transport.setReadTimeout(3000);
        this.client = RestClient.builder().baseUrl(url).requestFactory(transport).build();
        this.projectId = projectId;
    }
    @Override public Jwt decode(String token) throws JwtException {
        try {
            String[] segments = token.split("\\.", -1);
            if (segments.length != 3 || token.length() > 16000) throw new IllegalArgumentException();
            JsonNode payload = mapper.readTree(Base64.getUrlDecoder().decode(segments[1]));
            String uid = payload.path("sub").asText("");
            long now = Instant.now().getEpochSecond();
            if (uid.isBlank() || !payload.path("aud").asText().equals(projectId)
                    || !payload.path("iss").asText().equals("https://securetoken.google.com/" + projectId)
                    || payload.path("exp").asLong(0) <= now || payload.path("iat").asLong(0) > now
                    || !payload.path("email_verified").asBoolean(false)) throw new IllegalArgumentException();
            JsonNode lookup = client.post().uri("/identitytoolkit.googleapis.com/v1/accounts:lookup?key=local")
                    .contentType(MediaType.APPLICATION_JSON).body(Map.of("idToken", token))
                    .retrieve().body(JsonNode.class);
            if (lookup == null || !lookup.path("users").isArray() || lookup.path("users").isEmpty()
                    || !uid.equals(lookup.path("users").get(0).path("localId").asText())
                    || !lookup.path("users").get(0).path("emailVerified").asBoolean(false)) throw new IllegalArgumentException();
            return Jwt.withTokenValue(token).header("alg", "EMULATOR")
                    .issuer("https://securetoken.google.com/" + projectId).subject(uid)
                    .audience(java.util.List.of(projectId))
                    .issuedAt(Instant.ofEpochSecond(payload.path("iat").asLong()))
                    .expiresAt(Instant.ofEpochSecond(payload.path("exp").asLong()))
                    .claim("email_verified", true).claim("auth_time", payload.path("auth_time").asLong())
                    .build();
        } catch (Exception failure) { throw new BadJwtException("Invalid local Firebase session"); }
    }
}
