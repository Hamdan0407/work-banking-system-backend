package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="AURUM_INTEGRATION_DB", matches="true")
class RuntimePrivilegesDatabaseTest {
    @Autowired JdbcTemplate db;
    @Autowired DataSource dataSource;

    @Test void migrationGrantsDoNotPermitAuditMutationOrFlywayWrites() throws Exception {
        String role = "aurum_runtime_test_" + UUID.randomUUID().toString().replace("-", "");
        db.execute("create role " + role + " nologin");
        String grants = Files.readString(Path.of("docker/runtime-grants.sql"), StandardCharsets.UTF_8)
                .replace("aurum_runtime", role);
        ScriptUtils.executeSqlScript(DataSourceUtils.getConnection(dataSource),
                new ByteArrayResource(grants.getBytes(StandardCharsets.UTF_8)));
        assertTrue(privilege(role, "customer_workspace", "SELECT"));
        assertTrue(privilege(role, "customer_workspace", "INSERT"));
        assertTrue(privilege(role, "audit_event", "INSERT"));
        assertFalse(privilege(role, "audit_event", "UPDATE"));
        assertFalse(privilege(role, "audit_event", "DELETE"));
        assertFalse(privilege(role, "emulator_auth_event", "INSERT"));
        assertFalse(privilege(role, "flyway_schema_history", "UPDATE"));
        assertFalse(privilege(role, "transaction_category", "INSERT"));
        assertFalse(privilege(role, "monthly_budget", "DELETE"));
        assertFalse(privilege(role, "demo_operation_event", "UPDATE"));
        assertTrue(privilege(role, "nfc_cards", "INSERT"));
        assertTrue(privilege(role, "nfc_cards", "UPDATE"));
        assertTrue(privilege(role, "nfc_card_event", "INSERT"));
        assertFalse(privilege(role, "nfc_card_event", "UPDATE"));
        assertFalse(privilege(role, "nfc_card_event", "DELETE"));
    }

    private boolean privilege(String role, String table, String operation) {
        return Boolean.TRUE.equals(db.queryForObject(
                "select has_table_privilege(?, ?, ?)", Boolean.class, role, table, operation));
    }
}
