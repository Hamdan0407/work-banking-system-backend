package com.bankingsystem;

import java.time.Instant;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
public class WorkspaceController {
    private final WorkspaceRepository workspaces;
    private final ModeConfig.OperatingMode mode;

    public WorkspaceController(WorkspaceRepository workspaces, ModeConfig.OperatingMode mode) {
        this.workspaces = workspaces;
        this.mode = mode;
    }

    @GetMapping("/system")
    public Map<String, String> system() { return Map.of("mode", mode.name().toLowerCase(), "status", "ready"); }

    private Workspace owned(Jwt jwt) {
        String issuer = jwt.getIssuer() == null ? "" : jwt.getIssuer().toString();
        String subject = jwt.getSubject();
        if (issuer.isBlank() || subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return workspaces.findByIssuerAndSubjectAndMode(issuer, subject, mode.name()).orElseGet(() -> {
            String claimName = jwt.getClaimAsString("name");
            String displayName = claimName == null || claimName.isBlank() ? "Customer" : claimName;
            try {
                return workspaces.saveAndFlush(new Workspace(issuer, subject, mode.name(), displayName));
            } catch (DataIntegrityViolationException duplicate) {
                return workspaces.findByIssuerAndSubjectAndMode(issuer, subject, mode.name()).orElseThrow(() -> duplicate);
            }
        });
    }

    private Map<String, Object> summary(Workspace workspace) {
        return Map.of("workspaceId", workspace.id, "displayName", workspace.displayName, "mode", mode.name().toLowerCase(), "createdAt", workspace.createdAt, "onboardingStatus", workspace.onboardingStatus);
    }

    @GetMapping({"/me", "/workspace"})
    public Map<String, Object> me(@AuthenticationPrincipal Jwt jwt) { return summary(owned(jwt)); }

    @PostMapping("/me")
    public Map<String, Object> create(@AuthenticationPrincipal Jwt jwt) { return summary(owned(jwt)); }

    @GetMapping("/profile")
    public Map<String, Object> profile(@AuthenticationPrincipal Jwt jwt) {
        Workspace workspace = owned(jwt);
        return Map.of("userId", workspace.id, "displayName", workspace.displayName, "createdAt", workspace.createdAt, "updatedAt", workspace.updatedAt);
    }

    public record ProfileUpdate(String displayName) {}

    @PatchMapping("/profile")
    public Map<String, Object> updateProfile(@AuthenticationPrincipal Jwt jwt, @RequestBody ProfileUpdate update) {
        if (update == null || update.displayName() == null || update.displayName().isBlank() || update.displayName().length() > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Display name must be 1–100 characters");
        Workspace workspace = owned(jwt);
        workspace.displayName = update.displayName().trim();
        workspace.updatedAt = Instant.now();
        workspaces.save(workspace);
        return profile(jwt);
    }

    @GetMapping("/preferences")
    public Map<String, Object> preferences(@AuthenticationPrincipal Jwt jwt) { return Map.of("emailNotifications", owned(jwt).emailNotifications); }

    public record PreferencesUpdate(boolean emailNotifications) {}

    @PatchMapping("/preferences")
    public Map<String, Object> updatePreferences(@AuthenticationPrincipal Jwt jwt, @RequestBody PreferencesUpdate update) {
        if (update == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Workspace workspace = owned(jwt);
        workspace.emailNotifications = update.emailNotifications();
        workspace.updatedAt = Instant.now();
        workspaces.save(workspace);
        return preferences(jwt);
    }

    @GetMapping("/onboarding")
    public Map<String, String> onboarding(@AuthenticationPrincipal Jwt jwt) { return Map.of("status", owned(jwt).onboardingStatus); }
}
