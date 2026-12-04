package com.bankingsystem;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class CardFingerprintService {
    private final byte[] key;
    CardFingerprintService(@Value("${AURUM_NFC_HMAC_KEY:}") String encoded) {
        byte[] decoded;
        try { decoded = Base64.getDecoder().decode(encoded); }
        catch (IllegalArgumentException failure) { decoded = new byte[0]; }
        this.key = decoded.length >= 32 ? decoded.clone() : null;
    }
    byte[] fingerprint(String purpose,String value) {
        if (key == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"NFC linking unavailable");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key,"HmacSHA256"));
            return mac.doFinal((purpose + ":" + value).getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) { throw new IllegalStateException("NFC fingerprint unavailable"); }
    }
}
