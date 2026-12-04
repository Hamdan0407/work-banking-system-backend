package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ModeConfigTest {
    private final ModeConfig config = new ModeConfig();

    @Test void modeMustMatchDatabase() {
        assertThrows(IllegalStateException.class, () ->
                config.operatingMode("simulation", false, "jdbc:postgresql://localhost:5432/aurum_sandbox"));
        assertEquals(ModeConfig.OperatingMode.SIMULATION,
                config.operatingMode("simulation", false, "jdbc:postgresql://localhost:5432/aurum_simulation"));
    }

    @Test void productionFailsClosed() {
        assertThrows(IllegalStateException.class, () ->
                config.operatingMode("production", false, "jdbc:postgresql://localhost:5432/aurum_production"));
        assertThrows(IllegalStateException.class, () ->
                config.operatingMode("production", true, "jdbc:postgresql://localhost:5432/aurum_production"));
    }
}
