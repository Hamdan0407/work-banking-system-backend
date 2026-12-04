package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "AURUM_INTEGRATION_DB", matches = "true")
class WorkspaceDatabaseTest {
    @Autowired WorkspaceService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired BankConnectionService bank;

    @Test void mockConnectionsDeduplicateAndIsolate() throws Exception {
        String issuer = "https://securetoken.google.com/aurum-banking-project";
        Jwt first = Jwt.withTokenValue("test").header("alg", "none").issuer(issuer).subject("bank-a-" + UUID.randomUUID()).build();
        Jwt second = Jwt.withTokenValue("test").header("alg", "none").issuer(issuer).subject("bank-b-" + UUID.randomUUID()).build();
        UUID a = service.owned(first).id, b = service.owned(second).id;
        try {
            mvc.perform(get("/api/v1/bank/accounts")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/v1/bank/accounts").header("Authorization", "Bearer invalid"))
                    .andExpect(status().isUnauthorized());
            UUID session = (UUID) bank.start(first, "mock-horizon").get("sessionId");
            UUID id = (UUID) bank.complete(first, session).get("connectionId");
            assertEquals(2, bank.accounts(first).size());
            assertEquals(3, bank.transactions(first, null, null, null, 50, 0).size());
            bank.sync(first, id);
            assertEquals(3, bank.transactions(first, null, null, null, 50, 0).size());
            assertEquals(1, bank.transactions(first, null, java.time.LocalDate.of(2026,1,16), java.time.LocalDate.of(2026,1,16), 10, 0).size());
            assertEquals(1, bank.transactions(first, null, null, null, 1, 1).size());
            assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> bank.transactions(first, null, null, null, 101, 0));
            assertTrue(bank.accounts(second).isEmpty());
            assertTrue(bank.transactions(second, null, null, null, 50, 0).isEmpty());
            assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> bank.sync(second, id));
            bank.disconnect(first, id);
            assertTrue(bank.accounts(first).isEmpty());
            UUID again = (UUID) bank.start(first, "mock-horizon").get("sessionId");
            assertEquals(id, bank.complete(first, again).get("connectionId"));
            assertEquals(3, bank.transactions(first, null, null, null, 50, 0).size());
            UUID failureSession = (UUID) bank.start(first, "mock-failure").get("sessionId");
            UUID failureId = (UUID) bank.complete(first, failureSession).get("connectionId");
            assertEquals("FAILED", bank.sync(first, failureId).get("status"));
            assertEquals(2, bank.accounts(first).size());
            UUID expiredSession = (UUID) bank.start(first, "mock-expired").get("sessionId");
            bank.complete(first, expiredSession);
            assertTrue(bank.connections(first).stream().anyMatch(c -> c.get("status").equals("EXPIRED")));
            assertTrue(bank.connections(second).isEmpty());
        } finally {
            jdbc.update("delete from audit_event where workspace_id in (?, ?)", a, b);
            jdbc.update("delete from customer_workspace where id in (?, ?)", a, b);
        }
    }

    @Test void simultaneousFirstRequestsCreateOneWorkspace() throws Exception {
        String issuer = "https://securetoken.google.com/aurum-banking-project";
        String subject = "concurrent-" + UUID.randomUUID();
        Jwt identity = Jwt.withTokenValue("test").header("alg", "none")
                .issuer(issuer).subject(subject).build();
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> { start.await(); return service.owned(identity).id; });
            var second = pool.submit(() -> { start.await(); return service.owned(identity).id; });
            start.countDown();
            UUID id = first.get(20, TimeUnit.SECONDS);
            assertEquals(id, second.get(20, TimeUnit.SECONDS));
            assertEquals(1, jdbc.queryForObject("select count(*) from customer_workspace where identity_issuer = ? and identity_subject = ? and operating_mode = ?", Integer.class, issuer, subject, "SIMULATION"));
            jdbc.update("delete from audit_event where workspace_id = ?", id);
            jdbc.update("delete from customer_workspace where id = ?", id);
        }
    }

    @Test void firstLoginPersistsOnceAndIsolatesUsers() throws Exception {
        String issuer = "https://securetoken.google.com/aurum-banking-project";
        Jwt first = Jwt.withTokenValue("test").header("alg", "none").issuer(issuer)
                .subject("integration-" + UUID.randomUUID()).claim("name", "First Customer").build();
        Jwt second = Jwt.withTokenValue("test").header("alg", "none").issuer(issuer)
                .subject("integration-" + UUID.randomUUID()).claim("name", "Second Customer").build();
        Workspace one = service.owned(first);
        Workspace two = service.owned(second);
        try {
            assertEquals(one.id, service.owned(first).id);
            assertNotEquals(one.id, two.id);
            assertEquals("First Customer", service.updateProfile(first, "First Customer").displayName);
            assertEquals("Second Customer", service.owned(second).displayName);
            assertEquals(1, jdbc.queryForObject("select count(*) from customer_workspace where identity_issuer = ? and identity_subject = ? and operating_mode = ?", Integer.class, issuer, first.getSubject(), "SIMULATION"));
            assertFalse(service.activity(first).isEmpty());
            mvc.perform(get("/api/v1/workspace").with(jwt().jwt(first))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.workspaceId").value(one.id.toString()));
            mvc.perform(get("/api/v1/profile").with(jwt().jwt(first))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.displayName").value("First Customer"));
            mvc.perform(get("/api/v1/workspace").with(jwt().jwt(second))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.workspaceId").value(two.id.toString()));
            mvc.perform(get("/api/v1/workspace")).andExpect(status().isUnauthorized());
        } finally {
            jdbc.update("delete from audit_event where workspace_id in (?, ?)", one.id, two.id);
            jdbc.update("delete from customer_workspace where id in (?, ?)", one.id, two.id);
        }
    }
}
