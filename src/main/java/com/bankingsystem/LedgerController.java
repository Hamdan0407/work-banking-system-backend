package com.bankingsystem;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ledger")
public class LedgerController {
    private final LedgerService ledger;
    public LedgerController(LedgerService ledger) { this.ledger=ledger; }

    @GetMapping("/accounts")
    public List<Map<String,Object>> accounts(@AuthenticationPrincipal Jwt jwt) { return ledger.accounts(jwt); }

    @GetMapping("/journals/{id}")
    public Map<String,Object> journal(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return ledger.journal(jwt,id);
    }

    @GetMapping("/accounts/{id}/entries")
    public List<Map<String,Object>> entries(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,
                                            @RequestParam(defaultValue="0") int page) {
        return ledger.entries(jwt,id,page);
    }
}
