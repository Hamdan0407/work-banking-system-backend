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
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject("customer-1").build();
        Workspace owned = new Workspace("customer-1", "SIMULATION", "Customer One");
        when(repository.findBySubjectAndMode("customer-1", "SIMULATION")).thenReturn(Optional.of(owned));
        assertEquals(owned.id, controller.me(jwt).get("workspaceId"));
        verify(repository).findBySubjectAndMode("customer-1", "SIMULATION");
        Jwt other = Jwt.withTokenValue("test").header("alg", "none").subject("customer-2").build();
        assertThrows(ResponseStatusException.class, () -> controller.me(other));
    }
}
