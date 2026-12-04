package com.bankingsystem;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/bank")
public class BankConnectionController {
    private final BankConnectionService service;
    public BankConnectionController(BankConnectionService service) { this.service = service; }
    public record LinkRequest(String institutionId) {}
    @GetMapping("/institutions") public List<BankDataProvider.Institution> institutions() { return service.institutions(); }
    @PostMapping("/sessions") public Map<String,Object> start(@AuthenticationPrincipal Jwt jwt,@RequestBody LinkRequest request) {
        if(request==null || request.institutionId()==null || !request.institutionId().matches("[a-z0-9-]{3,80}")) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST);
        try { return service.start(jwt,request.institutionId()); }
        catch(IllegalArgumentException error) { throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown institution"); }
    }
    @PostMapping("/sessions/{id}/complete") public Map<String,Object> complete(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) { return service.complete(jwt,id); }
    @GetMapping("/connections") public List<Map<String,Object>> connections(@AuthenticationPrincipal Jwt jwt) { return service.connections(jwt); }
    @GetMapping("/accounts") public List<Map<String,Object>> accounts(@AuthenticationPrincipal Jwt jwt) { return service.accounts(jwt); }
    @GetMapping("/transactions") public List<Map<String,Object>> transactions(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required=false) UUID accountId,@RequestParam(required=false) LocalDate from,
            @RequestParam(required=false) LocalDate to,@RequestParam(defaultValue="50") int limit,@RequestParam(defaultValue="0") int offset) {
        return service.transactions(jwt,accountId,from,to,limit,offset);
    }
    @PostMapping("/connections/{id}/sync") public Map<String,Object> sync(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) { return service.sync(jwt,id); }
    @GetMapping("/connections/{id}/sync") public Map<String,Object> syncStatus(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return service.connections(jwt).stream().filter(c->c.get("id").equals(id)).findFirst().orElseThrow(()->new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    @DeleteMapping("/connections/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnect(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) { service.disconnect(jwt,id); }
}
