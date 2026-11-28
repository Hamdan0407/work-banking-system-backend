package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

class WorkspaceControllerTest {
    @Test void readsOnlyAuthenticatedSubjectsWorkspace() {
        WorkspaceRepository repository = mock(WorkspaceRepository.class);
        WorkspaceController controller = new WorkspaceController(repository, ModeConfig.OperatingMode.SIMULATION);
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").issuer("https://issuer.example/aurum").subject("customer-1").build();
        Workspace owned = new Workspace("https://issuer.example/aurum", "customer-1", "SIMULATION", "Customer One");
        when(repository.findByIssuerAndSubjectAndMode("https://issuer.example/aurum", "customer-1", "SIMULATION")).thenReturn(Optional.of(owned));
        assertEquals(owned.id, controller.me(jwt).get("workspaceId"));
        verify(repository).findByIssuerAndSubjectAndMode("https://issuer.example/aurum", "customer-1", "SIMULATION");
        Jwt other = Jwt.withTokenValue("test").header("alg", "none").issuer("https://issuer.example/aurum").subject("customer-2").build();
        when(repository.saveAndFlush(any(Workspace.class))).thenAnswer(call -> call.getArgument(0));
        assertNotEquals(owned.id, controller.me(other).get("workspaceId"));
    }
}
