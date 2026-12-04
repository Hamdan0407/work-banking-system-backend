package com.bankingsystem;

public interface CardIssuerResolver {
    CardIssuerResult resolve(CardIssuerInput input);
    record CardIssuerInput(String issuerIdentifier,String network,String cardType) {}
    record CardIssuerResult(String issuerIdentifier,String issuerName,String country) {}
}
