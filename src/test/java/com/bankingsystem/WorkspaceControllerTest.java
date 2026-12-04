package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

class WorkspaceControllerTest {
    private final WorkspaceRepository repository = mock(WorkspaceRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final WorkspaceService service = new WorkspaceService(repository, jdbc, ModeConfig.OperatingMode.SIMULATION);
    private final WorkspaceController controller = new WorkspaceController(service, ModeConfig.OperatingMode.SIMULATION);

    private Jwt identity(String issuer, String subject) {
        return Jwt.withTokenValue("test").header("alg", "none").issuer(issuer).subject(subject).build();
    }

    @Test void returnsOnlyWorkspaceOwnedByIssuerSubjectAndMode() {
        Workspace first = new Workspace("https://id.example/a", "same-subject", "SIMULATION", "First");
        Workspace second = new Workspace("https://id.example/b", "same-subject", "SIMULATION", "Second");
        when(repository.findByIssuerAndSubjectAndMode(first.issuer, first.subject, first.mode)).thenReturn(Optional.of(first));
        when(repository.findByIssuerAndSubjectAndMode(second.issuer, second.subject, second.mode)).thenReturn(Optional.of(second));
        assertEquals(first.id, controller.me(identity(first.issuer, first.subject)).get("workspaceId"));
        assertEquals(second.id, controller.me(identity(second.issuer, second.subject)).get("workspaceId"));
        verify(repository, never()).findById(any());
    }

    @Test void invalidProfileCannotChangeWorkspace() {
        Jwt jwt = identity("https://id.example/a", "customer");
        assertThrows(ResponseStatusException.class, () -> controller.updateProfile(jwt, new WorkspaceController.ProfileUpdate(" ")));
        assertThrows(ResponseStatusException.class, () -> controller.updatePreferences(jwt, new WorkspaceController.PreferencesUpdate(null)));
        verifyNoInteractions(repository, jdbc);
    }

    @Test void provisionsOnceWhenCalledRepeatedly() {
        Jwt jwt = identity("https://id.example/a", "new-customer");
        Workspace created = new Workspace("https://id.example/a", "new-customer", "SIMULATION", "Customer");
        when(repository.findByIssuerAndSubjectAndMode(created.issuer, created.subject, created.mode))
                .thenReturn(Optional.empty(), Optional.of(created), Optional.of(created));
        when(jdbc.update(contains("on conflict"), any(Object[].class))).thenReturn(1);
        assertEquals(created.id, controller.me(jwt).get("workspaceId"));
        assertEquals(created.id, controller.me(jwt).get("workspaceId"));
        verify(jdbc, times(1)).update(contains("on conflict"), any(Object[].class));
    }
}
