package com.bankingsystem;

import java.time.Instant;
import java.sql.Timestamp;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WorkspaceService {
    private final WorkspaceRepository workspaces;
    private final JdbcTemplate jdbc;
    private final ModeConfig.OperatingMode mode;

    public WorkspaceService(WorkspaceRepository workspaces, JdbcTemplate jdbc, ModeConfig.OperatingMode mode) {
        this.workspaces = workspaces;
        this.jdbc = jdbc;
        this.mode = mode;
    }

    @Transactional
    public Workspace owned(Jwt jwt) {
        String issuer = jwt.getIssuer() == null ? "" : jwt.getIssuer().toString();
        String subject = jwt.getSubject();
        if (issuer.isBlank() || subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return workspaces.findByIssuerAndSubjectAndMode(issuer, subject, mode.name()).orElseGet(() -> {
            String claimName = jwt.getClaimAsString("name");
            String displayName = claimName == null || claimName.isBlank() ? "Customer" : claimName.trim();
            if (displayName.length() > 100) displayName = displayName.substring(0, 100);
            Workspace candidate = new Workspace(issuer, subject, mode.name(), displayName);
            int inserted = jdbc.update("""
                    insert into customer_workspace
                      (id, identity_issuer, identity_subject, operating_mode, display_name,
                       created_at, updated_at, onboarding_status, email_notifications)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    on conflict (identity_issuer, identity_subject, operating_mode) do nothing
                    """, candidate.id, candidate.issuer, candidate.subject, candidate.mode,
                    candidate.displayName, Timestamp.from(candidate.createdAt), Timestamp.from(candidate.updatedAt),
                    candidate.onboardingStatus, candidate.emailNotifications);
            if (inserted == 1) audit(candidate, "WORKSPACE_CREATED");
            return workspaces.findByIssuerAndSubjectAndMode(issuer, subject, mode.name())
                    .orElseThrow(() -> new IllegalStateException("Workspace provisioning did not complete"));
        });
    }

    @Transactional
    public Workspace updateProfile(Jwt jwt, String displayName) {
        if (displayName == null || displayName.isBlank() || displayName.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Display name must be 1–100 characters");
        }
        Workspace workspace = owned(jwt);
        workspace.displayName = displayName.trim();
        workspace.updatedAt = Instant.now();
        workspaces.save(workspace);
        audit(workspace, "PROFILE_UPDATED");
        return workspace;
    }

    @Transactional
    public Workspace updatePreferences(Jwt jwt, boolean emailNotifications) {
        Workspace workspace = owned(jwt);
        workspace.emailNotifications = emailNotifications;
        workspace.updatedAt = Instant.now();
        workspaces.save(workspace);
        audit(workspace, "PREFERENCES_UPDATED");
        return workspace;
    }

    void recordSession(Workspace workspace,Jwt jwt) {
        Instant at=jwt.getClaimAsInstant("auth_time");
        if(at==null)return;
        for(String action:java.util.List.of("LOGIN","EMAIL_VERIFIED")){
            if(action.equals("EMAIL_VERIFIED")&&!Boolean.TRUE.equals(jwt.getClaim("email_verified")))continue;
            jdbc.update("""
                insert into audit_event(id,workspace_id,operating_mode,event_type,occurred_at,correlation_id,resource_type)
                values(?,?,?,?,now(),?,'SESSION') on conflict do nothing
                """,UUID.randomUUID(),workspace.id,workspace.mode,action,Long.toString(at.getEpochSecond()));
        }
    }

    private void audit(Workspace workspace, String eventType) {
        jdbc.update("""
                insert into audit_event (id, workspace_id, operating_mode, event_type, occurred_at)
                values (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), workspace.id, workspace.mode, eventType, Timestamp.from(Instant.now()));
    }

    @Transactional
    public List<Map<String, Object>> activity(Jwt jwt) {
        Workspace workspace = owned(jwt);
        return jdbc.query("""
                select event_type, occurred_at from audit_event
                where workspace_id = ? and operating_mode = ?
                order by occurred_at desc limit 50
                """, (result, row) -> Map.<String, Object>of(
                "eventType", result.getString("event_type"),
                "occurredAt", result.getTimestamp("occurred_at").toInstant()),
                workspace.id, workspace.mode);
    }
}
