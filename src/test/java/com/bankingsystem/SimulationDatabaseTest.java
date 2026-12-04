package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import static com.bankingsystem.SimulationRequests.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="AURUM_INTEGRATION_DB", matches="true")
@Transactional
class SimulationDatabaseTest {
    @Autowired SimulationController simulation;
    @Autowired BankConnectionService bank;
    @Autowired WorkspaceService workspaces;
    @Autowired JdbcTemplate db;

    @Test void repeatedConfirmationAndRefundPostExactlyOnce() {
        Jwt user = Jwt.withTokenValue("local-test").header("alg","none")
                .issuer("https://securetoken.google.com/aurum-banking-project")
                .subject("simulation-test-" + UUID.randomUUID()).build();
        UUID workspace = workspaces.owned(user).id;
        {
            UUID session = (UUID) bank.start(user, "mock-horizon").get("sessionId");
            bank.complete(user, session);
            UUID source = db.queryForObject("select id from connected_account where workspace_id=? order by id limit 1", UUID.class, workspace);
            BigDecimal opening = balance(source);
            UUID merchant = (UUID)((Map<?,?>)simulation.recipient(user,new Recipient("Demo bookstore",null,null))).get("id");
            var intent = new Intent(UUID.randomUUID(),"PAYMENT",source,merchant,new BigDecimal("12.50"),"INR","Books","SUCCESS");
            UUID payment = (UUID)((Map<?,?>)simulation.intent(user,intent)).get("id");
            assertEquals(payment,((Map<?,?>)simulation.intent(user,intent)).get("id"));
            simulation.transition(user,payment,"confirm");
            simulation.transition(user,payment,"confirm");
            assertEquals(0,opening.subtract(intent.amount()).compareTo(balance(source)));
            assertEquals(1,posts(source));
            assertEquals(1,db.queryForObject("select count(*) from ledger_journal where workspace_id=? and business_reference=? and status='POSTED'",Integer.class,workspace,"SIMULATION:"+payment+":"+source+":DEBIT"));
            assertEquals(2,db.queryForObject("select count(*) from ledger_entry e join ledger_journal j on j.id=e.journal_id where j.workspace_id=? and j.business_reference=?",Integer.class,workspace,"SIMULATION:"+payment+":"+source+":DEBIT"));
            simulation.transition(user,payment,"refund");
            simulation.transition(user,payment,"refund");
            assertEquals(0,opening.compareTo(balance(source)));
            assertEquals(2,posts(source));
            assertEquals(1,db.queryForObject("select count(*) from ledger_journal where workspace_id=? and business_reference=? and status='POSTED'",Integer.class,workspace,"SIMULATION:"+payment+":"+source+":CREDIT"));
            assertEquals(0,db.queryForObject("select count(*) from reportable_bank_transaction where account_id=? and provider='LOCAL_SIMULATION'",Integer.class,source));
            assertThrows(ResponseStatusException.class,()->simulation.transition(user,payment,"cancel"));
        }
    }
    private BigDecimal balance(UUID source) {
        return db.queryForObject("select amount from account_balance where account_id=?", BigDecimal.class, source);
    }
    private int posts(UUID source) {
        return db.queryForObject("select count(*) from bank_transaction where account_id=? and provider='LOCAL_SIMULATION'",Integer.class,source);
    }
}
