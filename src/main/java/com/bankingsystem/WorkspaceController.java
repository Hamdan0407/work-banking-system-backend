package com.bankingsystem;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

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
    public Map<String, String> system() {
        return Map.of("mode", mode.name().toLowerCase(), "status", "ready");
    }

    @GetMapping("/me")
    public Map<String, Object> me(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        Workspace workspace = workspaces.findBySubjectAndMode(jwt.getSubject(), mode.name())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND));
        return Map.of("workspaceId", workspace.id, "displayName", workspace.displayName, "mode", mode.name().toLowerCase());
    }

    @PostMapping("/me")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        String subject = jwt.getSubject();
        String claimName = jwt.getClaimAsString("name");
        String displayName = claimName == null || claimName.isBlank() ? "Customer" : claimName;
        Workspace workspace = workspaces.findBySubjectAndMode(subject, mode.name())
                .orElseGet(() -> workspaces.save(new Workspace(subject, mode.name(), displayName)));
        return Map.of("workspaceId", workspace.id, "displayName", workspace.displayName, "mode", mode.name().toLowerCase());
    }
}
