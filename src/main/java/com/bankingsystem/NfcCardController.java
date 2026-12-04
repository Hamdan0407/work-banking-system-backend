package com.bankingsystem;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/nfc/cards")
public class NfcCardController {
    private final NfcCardService cards;
    private final NfcPayloadValidator validator;
    NfcCardController(NfcCardService cards,NfcPayloadValidator validator) {
        this.cards=cards;this.validator=validator;
    }
    @PostMapping(path="/preview",consumes="application/json")
    public Map<String,Object> preview(@AuthenticationPrincipal Jwt jwt,@RequestBody JsonNode body) {
        return cards.preview(jwt,validator.preview(body));
    }
    @PostMapping(path="/confirm",consumes="application/json")
    public Map<String,Object> confirm(@AuthenticationPrincipal Jwt jwt,@RequestBody JsonNode body) {
        return cards.confirm(jwt,validator.confirmation(body));
    }
    @GetMapping
    public List<Map<String,Object>> list(@AuthenticationPrincipal Jwt jwt) { return cards.list(jwt); }
    @GetMapping("/{id}")
    public Map<String,Object> get(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) { return cards.get(jwt,id); }
    @PostMapping("/{id}/refresh")
    public Map<String,Object> refresh(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) { return cards.refresh(jwt,id); }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) { cards.remove(jwt,id); }
}
