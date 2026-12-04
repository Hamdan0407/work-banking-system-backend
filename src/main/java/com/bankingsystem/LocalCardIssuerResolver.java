package com.bankingsystem;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class LocalCardIssuerResolver implements CardIssuerResolver {
    private final JdbcTemplate db;
    LocalCardIssuerResolver(JdbcTemplate db) { this.db=db; }
    public CardIssuerResult resolve(CardIssuerInput input) {
        CardIssuerResult found = db.query("select issuer_identifier,issuer_name,country from nfc_issuer_catalog where issuer_identifier=?",
                rs -> rs.next() ? new CardIssuerResult(rs.getString(1),rs.getString(2),rs.getString(3)) : null,
                input.issuerIdentifier());
        return found == null ? unknown() : found;
    }
    private CardIssuerResult unknown() {
        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Issuer not in local catalog");
    }
}
