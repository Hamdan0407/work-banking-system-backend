package com.bankingsystem;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BankConnectionService {
    private final JdbcTemplate jdbc;
    private final WorkspaceService workspaces;
    private final BankDataProvider provider;
    private final ModeConfig.OperatingMode mode;
    public BankConnectionService(JdbcTemplate jdbc, WorkspaceService workspaces, BankDataProvider provider, ModeConfig.OperatingMode mode) {
        this.jdbc = jdbc; this.workspaces = workspaces; this.provider = provider; this.mode = mode;
    }
    private void localOnly() { if (mode == ModeConfig.OperatingMode.PRODUCTION) throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    private UUID owner(Jwt jwt) { localOnly(); return workspaces.owned(jwt).id; }
    public List<BankDataProvider.Institution> institutions() { localOnly(); return provider.institutions(); }
    @Transactional
    public Map<String,Object> start(Jwt jwt, String institutionId) {
        UUID owner = owner(jwt);
        provider.accounts(institutionId);
        UUID session = UUID.randomUUID();
        Instant expires = Instant.now().plusSeconds(600);
        jdbc.update("insert into bank_link_session(id,workspace_id,provider,institution_id,status,expires_at) values (?,?,?,?,?,?)",
                session, owner, "MOCK", institutionId, "PENDING", Timestamp.from(expires));
        return Map.of("sessionId", session, "institutionId", institutionId, "status", "PENDING", "expiresAt", expires);
    }
    @Transactional
    public Map<String,Object> complete(Jwt jwt, UUID sessionId) {
        UUID owner = owner(jwt);
        List<String> ids = jdbc.query("select institution_id from bank_link_session where id=? and workspace_id=? and status='PENDING' and expires_at>now() for update",
                (rs,n)->rs.getString(1), sessionId, owner);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Connection session unavailable");
        String institutionId = ids.getFirst();
        String institutionName = provider.institutions().stream().filter(i->i.id().equals(institutionId)).findFirst().orElseThrow().name();
        UUID connection = UUID.randomUUID();
        jdbc.update("""
            insert into bank_connection(id,workspace_id,provider,institution_id,institution_name,status,consent_expires_at)
            values (?,?,?,?,?,'ACTIVE',?) on conflict(workspace_id,provider,institution_id)
            do update set status='ACTIVE',consent_expires_at=excluded.consent_expires_at,updated_at=now()
            """, connection, owner, "MOCK", institutionId, institutionName, Timestamp.from(Instant.now().plusSeconds(86400 * 30)));
        jdbc.update("update bank_link_session set status='COMPLETED',updated_at=now() where id=? and workspace_id=?", sessionId, owner);
        UUID id = connectionId(owner, institutionId);
        syncOwned(owner, id, institutionId);
        return Map.of("connectionId", id, "status", "ACTIVE");
    }
    private UUID connectionId(UUID owner, String institutionId) {
        return jdbc.queryForObject("select id from bank_connection where workspace_id=? and provider='MOCK' and institution_id=?", UUID.class, owner, institutionId);
    }
    public List<Map<String,Object>> connections(Jwt jwt) {
        return jdbc.query("select id,institution_id,institution_name,status,sync_status,consent_expires_at,last_synced_at from bank_connection where workspace_id=? order by created_at",
                (rs,n)->Map.of("id",rs.getObject("id",UUID.class),"institutionId",rs.getString("institution_id"),"institutionName",rs.getString("institution_name"),
                    "status",rs.getString("status"),"syncStatus",rs.getString("sync_status"),
                    "consentExpiresAt",String.valueOf(rs.getTimestamp("consent_expires_at")),"lastSyncedAt",String.valueOf(rs.getTimestamp("last_synced_at"))), owner(jwt));
    }
    public List<Map<String,Object>> accounts(Jwt jwt) {
        return jdbc.query("""
            select a.id,a.connection_id,a.name,a.account_type,a.currency,a.account_mask,b.amount
            from connected_account a join account_balance b on b.account_id=a.id and b.workspace_id=a.workspace_id
            join bank_connection c on c.id=a.connection_id and c.workspace_id=a.workspace_id
            where a.workspace_id=? and c.status='ACTIVE' order by a.name
            """, (rs,n)->Map.of("id",rs.getObject("id",UUID.class),"connectionId",rs.getObject("connection_id",UUID.class),
                "name",rs.getString("name"),"type",rs.getString("account_type"),"currency",rs.getString("currency"),
                "mask",rs.getString("account_mask"),"balance",rs.getBigDecimal("amount")), owner(jwt));
    }
    public List<Map<String,Object>> transactions(Jwt jwt, UUID accountId, LocalDate from, LocalDate to, int limit, int offset) {
        if (limit < 1 || limit > 100 || offset < 0 || from != null && to != null && from.isAfter(to)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return jdbc.query("""
            select t.id,t.account_id,t.amount,t.currency,t.direction,t.merchant,t.description,t.transaction_date,t.pending,t.category_code
            from bank_transaction t join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id
            join bank_connection c on c.id=a.connection_id and c.workspace_id=a.workspace_id
            where t.workspace_id=? and c.status='ACTIVE' and (?::uuid is null or t.account_id=?)
              and (?::date is null or t.transaction_date>=?) and (?::date is null or t.transaction_date<=?)
            order by t.transaction_date desc,t.id limit ? offset ?
            """, (rs,n)->Map.of("id",rs.getObject("id",UUID.class),"accountId",rs.getObject("account_id",UUID.class),
                "amount",rs.getBigDecimal("amount"),"currency",rs.getString("currency"),"direction",rs.getString("direction"),
                "merchant",rs.getString("merchant"),"description",rs.getString("description"),
                "date",rs.getDate("transaction_date").toLocalDate(),"pending",rs.getBoolean("pending"),
                "category",rs.getString("category_code")), owner(jwt), accountId, accountId, from, from, to, to, limit, offset);
    }
    @Transactional
    public Map<String,Object> sync(Jwt jwt, UUID id) {
        UUID owner = owner(jwt);
        List<String> ids = jdbc.query("select institution_id from bank_connection where id=? and workspace_id=? and status='ACTIVE' and consent_expires_at>now() for update",
                (rs,n)->rs.getString(1), id, owner);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Connection expired or unavailable");
        syncOwned(owner,id,ids.getFirst());
        return Map.of("connectionId",id,"status",jdbc.queryForObject("select sync_status from bank_connection where id=? and workspace_id=?",String.class,id,owner));
    }
    private void syncOwned(UUID owner, UUID id, String institutionId) {
        if (institutionId.equals("mock-expired") || institutionId.equals("mock-revoked")) {
            jdbc.update("update bank_connection set status=?,sync_status='FAILED',updated_at=now() where id=? and workspace_id=?",
                institutionId.equals("mock-expired") ? "EXPIRED" : "REVOKED", id, owner);
            return;
        }
        try {
            provider.refresh(institutionId);
            var fetchedAccounts = provider.accounts(institutionId);
            var fetchedTransactions = provider.transactions(institutionId);
            for (var account : fetchedAccounts) {
                jdbc.update("""
                    insert into connected_account(id,workspace_id,connection_id,provider_account_id,name,account_type,currency,account_mask)
                    values(?,?,?,?,?,?,'INR',?) on conflict(workspace_id,connection_id,provider_account_id)
                    do update set name=excluded.name,updated_at=now()
                    """,UUID.randomUUID(),owner,id,account.id(),account.name(),account.type(),account.mask());
                UUID accountId = jdbc.queryForObject("select id from connected_account where workspace_id=? and connection_id=? and provider_account_id=?",UUID.class,owner,id,account.id());
                jdbc.update("""
                    insert into account_balance(account_id,workspace_id,amount,currency) values(?,?,?,'INR')
                    on conflict(account_id) do update set amount=excluded.amount,updated_at=now()
                    """,accountId,owner,account.balance());
            }
            for (var tx : fetchedTransactions) {
                List<UUID> accounts = jdbc.query("select id from connected_account where workspace_id=? and connection_id=? and provider_account_id=?",
                        (rs,n)->rs.getObject(1,UUID.class),owner,id,tx.accountId());
                if (accounts.isEmpty()) continue;
                jdbc.update("""
                    insert into bank_transaction(id,workspace_id,account_id,provider,provider_transaction_id,amount,currency,direction,merchant,description,transaction_date,pending,category_code)
                    values(?,?,?,'MOCK',?,?,'INR',?,?,?,?,?,?)
                    on conflict(workspace_id,provider,account_id,provider_transaction_id)
                    do update set pending=excluded.pending,updated_at=now()
                    """,UUID.randomUUID(),owner,accounts.getFirst(),tx.id(),tx.amount(),tx.direction(),tx.merchant(),tx.description(),tx.date(),tx.pending(),tx.category());
            }
            jdbc.update("update bank_connection set sync_status='SUCCESS',last_synced_at=now(),updated_at=now() where id=? and workspace_id=?",id,owner);
        } catch (RuntimeException failure) {
            jdbc.update("update bank_connection set sync_status='FAILED',updated_at=now() where id=? and workspace_id=?",id,owner);
        }
    }
    @Transactional
    public void disconnect(Jwt jwt, UUID id) {
        UUID owner=owner(jwt);
        int changed=jdbc.update("update bank_connection set status='DISCONNECTED',updated_at=now() where id=? and workspace_id=? and status<>'DISCONNECTED'",id,owner);
        if(changed==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
