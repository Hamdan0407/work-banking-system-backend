package com.bankingsystem;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import com.bankingsystem.SimulationRequests.*;

@RestController
@RequestMapping("/api/v1/demo")
public class SimulationController {
    private final SimulationService service;

    public SimulationController(SimulationService service) { this.service = service; }

    @GetMapping("/methods")
    public List<Map<String,Object>> methods(@AuthenticationPrincipal Jwt jwt) {
        return service.methods(jwt);
    }

    @PostMapping("/methods/{id}/receive-code")
    public Map<String,Object> issueCode(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return service.issueCode(jwt, id);
    }

    @GetMapping("/recipients")
    public List<Map<String,Object>> recipients(@AuthenticationPrincipal Jwt jwt) {
        return service.recipients(jwt);
    }

    @PostMapping("/recipients")
    public Map<String,Object> recipient(@AuthenticationPrincipal Jwt jwt,@RequestBody Recipient r) {
        return service.recipient(jwt, r);
    }

    @PostMapping("/operations")
    public Map<String,Object> intent(@AuthenticationPrincipal Jwt jwt,@RequestBody Intent r) {
        return service.intent(jwt, r);
    }

    @GetMapping("/operations")
    public List<Map<String,Object>> history(@AuthenticationPrincipal Jwt jwt,@RequestParam String kind,@RequestParam(defaultValue="0") int page) {
        return service.history(jwt, kind, page);
    }

    @GetMapping("/operations/{id}")
    public Map<String,Object> detail(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return service.detail(jwt, id);
    }

    @PostMapping("/operations/{id}/{action}")
    public Map<String,Object> transition(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable String action) {
        return service.transition(jwt, id, action);
    }

    @GetMapping("/cards")
    public List<Map<String,Object>> cards(@AuthenticationPrincipal Jwt jwt) {
        return service.cards(jwt);
    }

    @GetMapping("/cards/{id}")
    public Map<String,Object> card(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return service.card(jwt, id);
    }

    @GetMapping("/cards/{id}/activity")
    public List<Map<String,Object>> activity(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestParam(defaultValue="0") int page) {
        return service.activity(jwt, id, page);
    }

    @PostMapping("/cards/{id}")
    public Map<String,Object> control(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestBody Controls r) {
        return service.control(jwt, id, r);
    }
}