package com.bankingsystem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface BankDataProvider {
    record Institution(String id, String name) {}
    record Account(String id, String name, String type, String mask, BigDecimal balance) {}
    record Transaction(String id, String accountId, BigDecimal amount, String direction,
                       String merchant, String description, LocalDate date, boolean pending, String category) {}
    List<Institution> institutions();
    List<Account> accounts(String institutionId);
    List<Transaction> transactions(String institutionId);
    default void refresh(String institutionId) { accounts(institutionId); }
    default void disconnect(String institutionId) { accounts(institutionId); }
}
