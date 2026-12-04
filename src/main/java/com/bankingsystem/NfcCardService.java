package com.bankingsystem;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class NfcCardService {
    private final JdbcTemplate db;
    private final WorkspaceService workspaces;
    private final CardFingerprintService fingerprints;
    private final CardIssuerResolver issuers;
    private final CardImageMatcher images;
    NfcCardService(JdbcTemplate db,WorkspaceService workspaces,CardFingerprintService fingerprints,
            CardIssuerResolver issuers,CardImageMatcher images) {
        this.db=db;this.workspaces=workspaces;this.fingerprints=fingerprints;this.issuers=issuers;this.images=images;
    }

    @Transactional
    Map<String,Object> preview(Jwt jwt,NfcPayloadValidator.Metadata metadata) {
        UUID owner=workspaces.owned(jwt).id;
        CardIssuerResolver.CardIssuerResult issuer=issuers.resolve(
                new CardIssuerResolver.CardIssuerInput(metadata.issuerIdentifier(),metadata.network(),metadata.cardType()));
        CardImageMatcher.ImageMatch image=images.match(issuer.issuerIdentifier(),metadata.network(),metadata.cardType());
        byte[] nonce=fingerprints.fingerprint("nonce",owner+":"+metadata.nonce());
        byte[] fingerprint=fingerprints.fingerprint("card",metadata.tokenReference()+":"+metadata.issuerIdentifier()+":"+metadata.network());
        UUID id=UUID.randomUUID();
        Instant expires=Instant.now().plusSeconds(120);
        try {
            db.update("""
                insert into nfc_card_preview(id,workspace_id,issuer_identifier,network,card_type,technology,
                 last_four,token_reference,secure_fingerprint,nonce_fingerprint,card_image_id,image_match_type,status,expires_at)
                values(?,?,?,?,?,?,?,?,?,?,?,?, 'PREVIEWED',?)
                """,id,owner,metadata.issuerIdentifier(),metadata.network(),metadata.cardType(),metadata.technology(),
                metadata.lastFour(),metadata.tokenReference(),fingerprint,nonce,image.imageId(),image.matchType(),Timestamp.from(expires));
        } catch (DuplicateKeyException duplicate) { throw new ResponseStatusException(HttpStatus.CONFLICT,"NFC nonce already used"); }
        event(owner,null,id,"PREVIEWED");
        return Map.of("previewId",id,"issuerName",issuer.issuerName(),"network",metadata.network(),
                "cardType",metadata.cardType(),"lastFour",metadata.lastFour(),"imageKey",image.imageKey(),
                "imageMatchType",image.matchType(),"expiresAt",expires);
    }

    @Transactional
    Map<String,Object> confirm(Jwt jwt,UUID previewId) {
        UUID owner=workspaces.owned(jwt).id;
        Map<String,Object> preview;
        try {
            preview=db.queryForMap("""
                select issuer_identifier,network,card_type,last_four,token_reference,secure_fingerprint,
                       card_image_id,image_match_type,status,expires_at
                from nfc_card_preview where id=? and workspace_id=? for update
                """,previewId,owner);
        } catch (EmptyResultDataAccessException missing) { throw notFound(); }
        if (!"PREVIEWED".equals(preview.get("status"))) throw new ResponseStatusException(HttpStatus.CONFLICT,"Preview already used");
        if (!((Timestamp)preview.get("expires_at")).toInstant().isAfter(Instant.now())) {
            db.update("update nfc_card_preview set status='EXPIRED' where id=? and workspace_id=?",previewId,owner);
            throw new ResponseStatusException(HttpStatus.GONE,"Preview expired");
        }
        byte[] fingerprint=(byte[])preview.get("secure_fingerprint");
        Integer existing=db.queryForObject("""
                select count(*) from nfc_cards where workspace_id=? and secure_fingerprint=? and status='ACTIVE'
                """,Integer.class,owner,fingerprint);
        if (existing != null && existing > 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Card already linked");
        String issuerId=(String)preview.get("issuer_identifier");
        String network=(String)preview.get("network");
        String type=(String)preview.get("card_type");
        CardIssuerResolver.CardIssuerResult issuer=issuers.resolve(new CardIssuerResolver.CardIssuerInput(issuerId,network,type));
        UUID cardId=UUID.randomUUID();
        try {
            db.update("""
                insert into nfc_cards(id,workspace_id,issuer_name,issuer_identifier,network,card_type,country,
                  last_four,masked_number,secure_fingerprint,token_reference,card_image_id,image_match_type,status)
                values(?,?,?,?,?,?,?,?,?,?,?,?,?,'ACTIVE')
                """,cardId,owner,issuer.issuerName(),issuerId,network,type,issuer.country(),
                preview.get("last_four"),"•••• "+preview.get("last_four"),fingerprint,preview.get("token_reference"),
                preview.get("card_image_id"),preview.get("image_match_type"));
        } catch (DuplicateKeyException duplicate) { throw new ResponseStatusException(HttpStatus.CONFLICT,"Card already linked"); }
        db.update("update nfc_card_preview set status='CONFIRMED',consumed_at=now() where id=? and workspace_id=?",previewId,owner);
        event(owner,cardId,previewId,"CONFIRMED");
        return getOwned(owner,cardId);
    }

    List<Map<String,Object>> list(Jwt jwt) {
        UUID owner=workspaces.owned(jwt).id;
        return db.query("""
                select c.id,c.issuer_name,c.network,c.card_type,c.country,c.last_four,c.masked_number,
                  c.image_match_type,coalesce(i.image_key,'mock/generic-card') image_key,c.status,c.created_at,c.updated_at
                from nfc_cards c left join nfc_card_image_catalog i on i.id=c.card_image_id
                where c.workspace_id=? and c.status='ACTIVE' order by c.created_at desc
                """,(rs,n)->summary(rs),owner);
    }

    Map<String,Object> get(Jwt jwt,UUID id) { return getOwned(workspaces.owned(jwt).id,id); }

    @Transactional
    Map<String,Object> refresh(Jwt jwt,UUID id) {
        UUID owner=workspaces.owned(jwt).id;
        Map<String,Object> card;
        try {
            card=db.queryForMap("select issuer_identifier,network,card_type from nfc_cards where id=? and workspace_id=? and status='ACTIVE' for update",id,owner);
        } catch (EmptyResultDataAccessException missing) { throw notFound(); }
        String issuerId=(String)card.get("issuer_identifier"),network=(String)card.get("network"),type=(String)card.get("card_type");
        CardIssuerResolver.CardIssuerResult issuer=issuers.resolve(new CardIssuerResolver.CardIssuerInput(issuerId,network,type));
        CardImageMatcher.ImageMatch image=images.match(issuerId,network,type);
        db.update("""
                update nfc_cards set issuer_name=?,country=?,card_image_id=?,image_match_type=?,updated_at=now()
                where id=? and workspace_id=? and status='ACTIVE'
                """,issuer.issuerName(),issuer.country(),image.imageId(),image.matchType(),id,owner);
        event(owner,id,null,"REFRESHED");
        return getOwned(owner,id);
    }

    @Transactional
    void remove(Jwt jwt,UUID id) {
        UUID owner=workspaces.owned(jwt).id;
        if (db.update("update nfc_cards set status='REMOVED',updated_at=now() where id=? and workspace_id=? and status='ACTIVE'",id,owner)!=1)
            throw notFound();
        event(owner,id,null,"REMOVED");
    }

    private Map<String,Object> getOwned(UUID owner,UUID id) {
        Map<String,Object> found=db.query("""
                select c.id,c.issuer_name,c.network,c.card_type,c.country,c.last_four,c.masked_number,
                  c.image_match_type,coalesce(i.image_key,'mock/generic-card') image_key,c.status,c.created_at,c.updated_at
                from nfc_cards c left join nfc_card_image_catalog i on i.id=c.card_image_id
                where c.id=? and c.workspace_id=? and c.status='ACTIVE'
                """,rs->rs.next()?summary(rs):null,id,owner);
        return found == null ? missing() : found;
    }
    private Map<String,Object> missing() { throw notFound(); }
    private Map<String,Object> summary(java.sql.ResultSet rs) throws java.sql.SQLException {
        return Map.ofEntries(Map.entry("id",rs.getObject("id")),Map.entry("issuerName",rs.getString("issuer_name")),
                Map.entry("network",rs.getString("network")),Map.entry("cardType",rs.getString("card_type")),
                Map.entry("country",rs.getString("country")),Map.entry("lastFour",rs.getString("last_four")),
                Map.entry("maskedNumber",rs.getString("masked_number")),Map.entry("imageMatchType",rs.getString("image_match_type")),
                Map.entry("imageKey",rs.getString("image_key")),Map.entry("status",rs.getString("status")),
                Map.entry("createdAt",rs.getTimestamp("created_at").toInstant()),
                Map.entry("updatedAt",rs.getTimestamp("updated_at").toInstant()));
    }
    private void event(UUID owner,UUID card,UUID preview,String type) {
        db.update("insert into nfc_card_event(id,workspace_id,card_id,preview_id,event_type) values(?,?,?,?,?)",
                UUID.randomUUID(),owner,card,preview,type);
    }
    private ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND,"NFC card not found"); }
}
