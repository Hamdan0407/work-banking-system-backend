package com.bankingsystem;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class NfcPayloadValidator {
    private static final Set<String> FIELDS = Set.of("technology","network","cardType",
            "issuerIdentifier","lastFour","tokenReference","nonce","clientTimestamp");
    record Metadata(String technology,String network,String cardType,String issuerIdentifier,
            String lastFour,String tokenReference,String nonce,Instant clientTimestamp) {}

    Metadata preview(JsonNode body) {
        if (body == null || !body.isObject() || body.size() != FIELDS.size()) throw bad();
        body.fieldNames().forEachRemaining(field -> { if (!FIELDS.contains(field)) throw bad(); });
        String technology = value(body,"technology","(ISO_DEP|NFC_A|NFC_B)");
        String network = value(body,"network","(VISA|MASTERCARD|RUPAY)");
        String type = value(body,"cardType","(DEBIT|CREDIT|PREPAID)");
        String issuer = value(body,"issuerIdentifier","[A-Z][A-Z0-9_]{2,39}");
        String lastFour = value(body,"lastFour","[0-9]{4}");
        String token = value(body,"tokenReference","tok_[A-Za-z0-9_-]{24,120}");
        String nonce = value(body,"nonce","nfc_[A-Za-z0-9_-]{24,120}");
        if (token.substring(4).matches("[0-9]+")) throw bad();
        Instant timestamp;
        try {
            if (!body.path("clientTimestamp").isTextual()) throw bad();
            timestamp = Instant.parse(body.get("clientTimestamp").textValue());
        } catch (RuntimeException failure) { throw bad(); }
        if (Duration.between(timestamp,Instant.now()).abs().compareTo(Duration.ofMinutes(5)) > 0) throw bad();
        return new Metadata(technology,network,type,issuer,lastFour,token,nonce,timestamp);
    }

    UUID confirmation(JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 1 ||
                !body.has("previewId") || !body.get("previewId").isTextual()) throw bad();
        try { return UUID.fromString(body.get("previewId").textValue()); }
        catch (IllegalArgumentException failure) { throw bad(); }
    }

    private String value(JsonNode body,String key,String pattern) {
        JsonNode node = body.get(key);
        if (node == null || !node.isTextual() || !node.textValue().matches(pattern)) throw bad();
        return node.textValue();
    }
    static ResponseStatusException bad() { return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid NFC metadata"); }
}
