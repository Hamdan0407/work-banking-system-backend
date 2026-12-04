package com.bankingsystem;

import java.math.BigDecimal;
import java.util.UUID;

public final class SimulationRequests {
    private SimulationRequests() {}
    public record Recipient(String label,UUID destination,UUID receiveCode){}
    public record Intent(UUID requestKey,String kind,UUID source,UUID recipient,BigDecimal amount,String currency,String note,String scenario){}
    public record Controls(String action,Boolean confirmed,BigDecimal limit,Boolean online,Boolean contactless,Boolean international){}
}