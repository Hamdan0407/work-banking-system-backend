package com.bankingsystem;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class LocalCardImageMatcher implements CardImageMatcher {
    private final JdbcTemplate db;
    LocalCardImageMatcher(JdbcTemplate db) { this.db=db; }
    public ImageMatch match(String issuer,String network,String type) {
        return db.query("""
                select id,image_key,verified_match from nfc_card_image_catalog
                where issuer_identifier=? and network=? and card_type=?
                """, rs -> rs.next() && rs.getBoolean(3)
                    ? new ImageMatch((java.util.UUID)rs.getObject(1),rs.getString(2),"VERIFIED")
                    : new ImageMatch(null,"mock/generic-card","GENERIC"),issuer,network,type);
    }
}
