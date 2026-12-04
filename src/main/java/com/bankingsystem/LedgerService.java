package com.bankingsystem;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Internal, workspace-scoped accounting for simulated movements only. */
@Service
public class LedgerService {
    public record Posting(UUID account, String direction, BigDecimal amount) {}
    private final JdbcTemplate db;
    private final WorkspaceService workspaces;

    public LedgerService(JdbcTemplate db, WorkspaceService workspaces) {
        this.db = db;
        this.workspaces = workspaces;
    }

    private static void money(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2 ||
            amount.precision() - amount.scale() > 16)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid ledger amount");
    }

    private UUID account(UUID workspace, String key, String type, String description) {
        UUID candidate = UUID.randomUUID();
        db.update("insert into ledger_account(id,workspace_id,account_key,account_type,description,currency) " +
                  "values(?,?,?,?,?,'INR') on conflict(workspace_id,account_key) do nothing",
                  candidate,workspace,key,type,description);
        return db.queryForObject("select id from ledger_account where workspace_id=? and account_key=?",
                                 UUID.class,workspace,key);
    }

    /** The bank balance is external. This account measures only the local simulation delta. */
    @Transactional
    public void postSimulation(UUID workspace, UUID connectedAccount, UUID operation,
                               String movement, BigDecimal amount) {
        money(amount);
        if (!List.of("DEBIT","CREDIT").contains(movement))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var row = db.queryForList("select b.simulation_delta from account_balance b " +
                "join connected_account a on a.id=b.account_id and a.workspace_id=b.workspace_id " +
                "where b.workspace_id=? and b.account_id=? for update of b",workspace,connectedAccount);
        if (row.size()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        UUID memo = account(workspace,"SIMULATED:"+connectedAccount,"ASSET","Simulated bank balance adjustment");
        UUID clearing = account(workspace,"SIMULATION_CLEARING","EQUITY","Simulated movement clearing");
        // An explicit snapshot carries pre-ledger simulation deltas. It is not historical activity.
        Integer prior = db.queryForObject("select count(*) from ledger_entry where account_id=?",Integer.class,memo);
        if (prior == 0) {
            BigDecimal opening = (BigDecimal)row.getFirst().get("simulation_delta");
            if (opening.signum()!=0) {
                BigDecimal absolute = opening.abs();
                post(workspace,"LEGACY_DELTA_SNAPSHOT:"+connectedAccount,
                     "Pre-ledger simulation delta snapshot", "INR",
                     List.of(new Posting(memo,opening.signum()>0?"DEBIT":"CREDIT",absolute),
                             new Posting(clearing,opening.signum()>0?"CREDIT":"DEBIT",absolute)));
            }
        }
        post(workspace,"SIMULATION:"+operation+":"+connectedAccount+":"+movement,
             "Simulated operation", "INR",
             List.of(new Posting(memo,movement.equals("CREDIT")?"DEBIT":"CREDIT",amount),
                     new Posting(clearing,movement.equals("CREDIT")?"CREDIT":"DEBIT",amount)));
    }

    @Transactional
    public UUID post(UUID workspace, String reference, String description, String currency,
                     List<Posting> entries) {
        if (!"INR".equals(currency) || reference == null || reference.isBlank() || reference.length()>160 ||
            description == null || description.isBlank() || description.length()>160 || entries == null || entries.size()<2)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid journal");
        BigDecimal debit=BigDecimal.ZERO, credit=BigDecimal.ZERO;
        for (Posting entry:entries) {
            money(entry.amount());
            if (entry.account()==null || !List.of("DEBIT","CREDIT").contains(entry.direction()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid entry");
            if (entry.direction().equals("DEBIT")) debit=debit.add(entry.amount());
            else credit=credit.add(entry.amount());
        }
        if (debit.signum()<=0 || debit.compareTo(credit)!=0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unbalanced journal");
        UUID journal=UUID.randomUUID();
        db.update("insert into ledger_journal(id,workspace_id,business_reference,description,currency,status) " +
                  "values(?,?,?,?,'INR','DRAFT')",journal,workspace,reference,description);
        for (Posting entry:entries)
            db.update("insert into ledger_entry(id,workspace_id,journal_id,account_id,direction,amount,currency) " +
                      "values(?,?,?,?,?,?,'INR')",UUID.randomUUID(),workspace,journal,
                      entry.account(),entry.direction(),entry.amount());
        db.update("update ledger_journal set status='POSTED',posted_at=now() where id=? and workspace_id=?",journal,workspace);
        return journal;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> accounts(Jwt jwt) {
        UUID workspace=workspaces.owned(jwt).id;
        return db.queryForList("select a.id,a.account_key,a.account_type,a.description,a.currency,"+
            "coalesce(sum(case when e.id is null then 0 " +
            "when (a.account_type in ('ASSET','EXPENSE') and e.direction='DEBIT') " +
            "or (a.account_type in ('LIABILITY','EQUITY','REVENUE') and e.direction='CREDIT') " +
            "then e.amount else -e.amount end),0) as balance " +
            "from ledger_account a left join ledger_entry e on e.account_id=a.id " +
            "where a.workspace_id=? group by a.id order by a.account_key",workspace);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> journal(Jwt jwt,UUID id) {
        UUID workspace=workspaces.owned(jwt).id;
        var rows=db.queryForList("select id,business_reference,description,currency,status,created_at,posted_at " +
                                 "from ledger_journal where workspace_id=? and id=?",workspace,id);
        if (rows.size()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var result=rows.getFirst();
        result.put("entries",db.queryForList("select id,account_id,direction,amount,currency,created_at " +
                                           "from ledger_entry where workspace_id=? and journal_id=? order by created_at,id",workspace,id));
        return result;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> entries(Jwt jwt,UUID account,int page) {
        if(page<0 || page>100000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        UUID workspace=workspaces.owned(jwt).id;
        if(db.queryForObject("select count(*) from ledger_account where workspace_id=? and id=?",Integer.class,workspace,account)!=1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return db.queryForList("select e.id,e.journal_id,e.direction,e.amount,e.currency,e.created_at " +
            "from ledger_entry e where e.workspace_id=? and e.account_id=? order by e.created_at desc,e.id desc limit 20 offset ?",
            workspace,account,page*20);
    }
}
