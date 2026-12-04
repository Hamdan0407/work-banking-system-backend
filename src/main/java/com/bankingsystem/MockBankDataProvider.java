package com.bankingsystem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class MockBankDataProvider implements BankDataProvider {
    public List<Institution> institutions() {
        return List.of(new Institution("mock-horizon", "Horizon Bank (sample)"),
                new Institution("mock-river", "River Cooperative (sample)"),
                new Institution("mock-expired", "Expired consent (test)"),
                new Institution("mock-revoked", "Revoked consent (test)"),
                new Institution("mock-failure", "Sync failure (test)"));
    }
    public List<Account> accounts(String institutionId) {
        if (institutions().stream().noneMatch(i -> i.id().equals(institutionId))) throw new IllegalArgumentException("Unknown institution");
        if (institutionId.equals("mock-river")) return List.of(new Account("river-savings", "Savings", "SAVINGS", "2048", new BigDecimal("45321.50")));
        return List.of(new Account("horizon-savings", "Everyday savings", "SAVINGS", "4829", new BigDecimal("128450.50")),
                new Account("horizon-current", "Current account", "CURRENT", "9012", new BigDecimal("76230.00")));
    }
    public List<Transaction> transactions(String institutionId) {
        if (institutionId.equals("mock-failure")) throw new IllegalStateException("Mock provider is unavailable");
        String account = institutionId.equals("mock-river") ? "river-savings" : "horizon-savings";
        LocalDate day = LocalDate.of(2026, 1, 15);
        Transaction salary = new Transaction("salary-001", account, new BigDecimal("85000.00"), "CREDIT", "Employer", "Salary", day, false, "INCOME");
        Transaction grocery = new Transaction("grocery-001", account, new BigDecimal("1240.00"), "DEBIT", "Market", "Groceries", day.plusDays(1), false, "FOOD");
        return List.of(salary, grocery, grocery, new Transaction("pending-001", account, new BigDecimal("299.00"), "DEBIT", "Cafe", "Coffee", day.plusDays(2), true, "FOOD"));
    }
}
