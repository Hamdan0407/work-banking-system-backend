package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="AURUM_INTEGRATION_DB", matches="true")
class LedgerDatabaseTest {
    @Autowired LedgerService ledger;
    @Autowired JdbcTemplate db;
    @Autowired WorkspaceService workspaces;

    private Jwt user() {
        return Jwt.withTokenValue("local-test").header("alg","none")
            .issuer("https://securetoken.google.com/aurum-banking-project")
            .subject("ledger-test-"+UUID.randomUUID()).build();
    }
    private UUID account(UUID workspace,String key,String type) {
        UUID id=UUID.randomUUID();
        db.update("insert into ledger_account(id,workspace_id,account_key,account_type,description,currency) " +
                  "values(?,?,?,?,?,'INR')",id,workspace,key,type,key);
        return id;
    }

    @Test void balancedPostingAndIsolation() {
        Jwt a=user(), b=user();
        UUID wa=workspaces.owned(a).id, wb=workspaces.owned(b).id;
        UUID asset=account(wa,"TEST_ASSET","ASSET"), equity=account(wa,"TEST_EQUITY","EQUITY");
        UUID journal=ledger.post(wa,"test:"+UUID.randomUUID(),"Test opening snapshot","INR",
            List.of(new LedgerService.Posting(asset,"DEBIT",new BigDecimal("12.50")),
                    new LedgerService.Posting(equity,"CREDIT",new BigDecimal("12.50"))));
        assertEquals(2,ledger.entries(a,asset,0).size()+ledger.entries(a,equity,0).size());
        assertEquals("POSTED",ledger.journal(a,journal).get("status"));
        assertThrows(ResponseStatusException.class,()->ledger.journal(b,journal));
        assertThrows(ResponseStatusException.class,()->ledger.entries(b,asset,0));
        assertTrue(ledger.accounts(a).stream().anyMatch(row -> asset.equals(row.get("id")) &&
            new BigDecimal("12.50").compareTo((BigDecimal)row.get("balance"))==0));
        assertFalse(ledger.accounts(b).stream().anyMatch(row -> asset.equals(row.get("id"))));
        assertNotEquals(wa,wb);
    }

    @Test void invalidPostingsAreRejectedBeforePersistence() {
        UUID w=workspaces.owned(user()).id;
        UUID a=account(w,"A","ASSET"), b=account(w,"B","EQUITY");
        int before=db.queryForObject("select count(*) from ledger_journal where workspace_id=?",Integer.class,w);
        for(BigDecimal invalid:List.of(BigDecimal.ZERO,new BigDecimal("-1"),new BigDecimal("1.001")))
            assertThrows(ResponseStatusException.class,()->ledger.post(w,"invalid:"+UUID.randomUUID(),"Invalid","INR",
                List.of(new LedgerService.Posting(a,"DEBIT",invalid),new LedgerService.Posting(b,"CREDIT",invalid))));
        assertThrows(ResponseStatusException.class,()->ledger.post(w,"unbalanced","Invalid","INR",
            List.of(new LedgerService.Posting(a,"DEBIT",BigDecimal.ONE),
                    new LedgerService.Posting(b,"CREDIT",new BigDecimal("2")))));
        assertThrows(ResponseStatusException.class,()->ledger.post(w,"currency","Invalid","USD",
            List.of(new LedgerService.Posting(a,"DEBIT",BigDecimal.ONE),
                    new LedgerService.Posting(b,"CREDIT",BigDecimal.ONE))));
        assertEquals(before,db.queryForObject("select count(*) from ledger_journal where workspace_id=?",Integer.class,w));
    }
}
