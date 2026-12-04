package com.bankingsystem;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
public class WorkspaceController {
    private final WorkspaceService workspaces;
    private final ModeConfig.OperatingMode mode;

    public WorkspaceController(WorkspaceService workspaces, ModeConfig.OperatingMode mode) {
        this.workspaces = workspaces;
        this.mode = mode;
    }

    @GetMapping("/system")
    public Map<String, String> system() {
        return Map.of("mode", mode.name().toLowerCase(), "status", "ready");
    }

    private Map<String, Object> summary(Workspace workspace) {
        return Map.of("workspaceId", workspace.id, "displayName", workspace.displayName,
                "mode", mode.name().toLowerCase(), "createdAt", workspace.createdAt,
                "onboardingStatus", workspace.onboardingStatus);
    }

    @GetMapping({"/me", "/workspace"})
    public Map<String, Object> me(@AuthenticationPrincipal Jwt jwt) {
        Workspace workspace = workspaces.owned(jwt);
        workspaces.recordSession(workspace,jwt);
        return summary(workspace);
    }

    @PostMapping("/me")
    public Map<String, Object> create(@AuthenticationPrincipal Jwt jwt) {
        return me(jwt);
    }

    private Map<String, Object> profile(Workspace workspace) {
        return Map.of("userId", workspace.id, "displayName", workspace.displayName,
                "createdAt", workspace.createdAt, "updatedAt", workspace.updatedAt);
    }

    @GetMapping("/profile")
    public Map<String, Object> profile(@AuthenticationPrincipal Jwt jwt) {
        return profile(workspaces.owned(jwt));
    }

    public record ProfileUpdate(String displayName) {}

    @PatchMapping("/profile")
    public Map<String, Object> updateProfile(@AuthenticationPrincipal Jwt jwt, @RequestBody ProfileUpdate update) {
        if (update == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return profile(workspaces.updateProfile(jwt, update.displayName()));
    }

    @GetMapping("/preferences")
    public Map<String, Object> preferences(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("emailNotifications", workspaces.owned(jwt).emailNotifications);
    }

    public record PreferencesUpdate(Boolean emailNotifications) {}

    @PatchMapping("/preferences")
    public Map<String, Object> updatePreferences(@AuthenticationPrincipal Jwt jwt, @RequestBody PreferencesUpdate update) {
        if (update == null || update.emailNotifications() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "emailNotifications is required");
        }
        return Map.of("emailNotifications", workspaces.updatePreferences(jwt, update.emailNotifications()).emailNotifications);
    }

    @GetMapping("/onboarding")
    public Map<String, String> onboarding(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("status", workspaces.owned(jwt).onboardingStatus);
    }

    @GetMapping("/security/activity")
    public Map<String, Object> securityActivity(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("events", workspaces.activity(jwt));
    }
}
