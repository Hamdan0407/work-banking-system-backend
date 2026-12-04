package com.bankingsystem;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ModeConfig {
    @Bean
    OperatingMode operatingMode(@Value("${aurum.mode}") String raw,
                                @Value("${aurum.production-enabled}") boolean productionEnabled,
                                @Value("${spring.datasource.url}") String databaseUrl) {
        OperatingMode mode = OperatingMode.valueOf(raw.toUpperCase());
        if (mode == OperatingMode.PRODUCTION) {
            throw new IllegalStateException("Production mode requires real bank, payment, card, and assistant providers");
        }
        if (!databaseUrl.endsWith("aurum_" + raw.toLowerCase())) {
            throw new IllegalStateException("Database name must match the AURUM operating mode");
        }
        return mode;
    }

    public enum OperatingMode { SIMULATION, SANDBOX, PRODUCTION }
}
