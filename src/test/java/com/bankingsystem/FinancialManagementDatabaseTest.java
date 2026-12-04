package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="AURUM_INTEGRATION_DB",matches="true")
class FinancialManagementDatabaseTest {
 @Autowired FinancialManagementService finance;
 @Autowired BankConnectionService bank;
 @Autowired WorkspaceService workspaces;
 @Autowired JdbcTemplate db;
 @Autowired MockMvc mvc;
 private Jwt user() {return Jwt.withTokenValue("test").header("alg","none")
  .issuer("https://securetoken.google.com/aurum-banking-project").subject("finance-"+UUID.randomUUID()).build();}
 @Test void categoriesBudgetsGoalsRecurringAndIsolation() throws Exception {
  Jwt a=user(),b=user();UUID ownerA=workspaces.owned(a).id,ownerB=workspaces.owned(b).id;
  try {
   mvc.perform(get("/api/v1/finance/budgets")).andExpect(status().isUnauthorized());
   UUID session=(UUID)bank.start(a,"mock-horizon").get("sessionId");bank.complete(a,session);
   Map<String,Object> page=finance.transactions(a,null,null,null,null,null,null,null,null,null,"date","desc",0,20);
   assertEquals(3L,page.get("total"));
   assertEquals(1,((java.util.List<?>)finance.transactions(a,"Market",null,null,"DEBIT",false,null,null,null,null,"amount","asc",0,1).get("items")).size());
   assertThrows(ResponseStatusException.class,()->finance.transactions(a,null,null,null,null,null,null,null,null,null,"bad","desc",0,20));
   UUID tx=(UUID)((Map<?,?>)((java.util.List<?>)page.get("items")).get(0)).get("id");
   assertEquals("TRAVEL",finance.category(a,tx,new FinancialManagementController.CategoryRequest("TRAVEL")).get("category"));
   assertThrows(ResponseStatusException.class,()->finance.category(b,tx,new FinancialManagementController.CategoryRequest("FOOD")));
   Map<String,Object> summary=finance.summary(a,"CUSTOM",LocalDate.of(2026,1,1),LocalDate.of(2026,1,31));
   assertEquals(0,new BigDecimal("85000.00").compareTo((BigDecimal)summary.get("income")));
   assertEquals(0,new BigDecimal("1240.00").compareTo((BigDecimal)summary.get("expenses")));
   assertEquals(1,((java.util.List<?>)summary.get("monthlyTotals")).size());
   assertEquals(2,((java.util.List<?>)summary.get("accountTotals")).size());
   UUID grocery=(UUID)((java.util.List<Map<String,Object>>)page.get("items")).stream().filter(row->"Market".equals(row.get("merchant"))).findFirst().orElseThrow().get("id");
   finance.category(a,grocery,new FinancialManagementController.CategoryRequest("TRANSFER"));
   assertEquals(0,BigDecimal.ZERO.compareTo((BigDecimal)finance.summary(a,"CUSTOM",LocalDate.of(2026,1,1),LocalDate.of(2026,1,31)).get("expenses")));
   finance.category(a,grocery,new FinancialManagementController.CategoryRequest("FOOD"));
   assertThrows(ResponseStatusException.class,()->finance.category(a,grocery,new FinancialManagementController.CategoryRequest("INVALID")));
   var budget=new FinancialManagementController.BudgetRequest("FOOD",LocalDate.of(2026,1,1),new BigDecimal("1000.00"),"ACTIVE");
   UUID budgetId=(UUID)finance.createBudget(a,budget).get("id");
   assertThrows(ResponseStatusException.class,()->finance.createBudget(a,budget));
   assertEquals(0,new BigDecimal("1240.00").compareTo((BigDecimal)finance.budgets(a).getFirst().get("spent")));
   assertEquals("EXCEEDED",finance.budgets(a).getFirst().get("progressState"));
   assertEquals(124,finance.budgets(a).getFirst().get("percentUsed"));
   assertEquals(1,((java.util.List<?>)finance.insights(a,"CUSTOM",LocalDate.of(2026,1,1),LocalDate.of(2026,1,31)).get("topMerchants")).size());
   assertTrue(finance.budgets(b).isEmpty());
   assertThrows(ResponseStatusException.class,()->finance.updateBudget(b,budgetId,budget));
   var goal=new FinancialManagementController.GoalRequest("Emergency fund",null,new BigDecimal("5000.00"),LocalDate.of(2027,1,1),"ACTIVE");
   UUID goalId=(UUID)finance.createGoal(a,goal).get("id");
   UUID contribution=(UUID)finance.contribute(a,goalId,new FinancialManagementController.ContributionRequest(new BigDecimal("2000.00"),"Planning entry")).get("id");
   assertEquals(0,new BigDecimal("2000.00").compareTo((BigDecimal)finance.goals(a).getFirst().get("currentAmount")));
   assertEquals(40,finance.goals(a).getFirst().get("percentComplete"));
   assertEquals(1,finance.contributions(a,goalId).size());
   assertThrows(ResponseStatusException.class,()->finance.contribute(a,goalId,new FinancialManagementController.ContributionRequest(new BigDecimal("4000.00"),null)));
   assertThrows(ResponseStatusException.class,()->finance.removeContribution(b,goalId,contribution));
   finance.removeContribution(a,goalId,contribution);
   var reminder=new FinancialManagementController.ReminderRequest(tx,"Rent",new BigDecimal("750.00"),"HOUSING","MONTHLY",LocalDate.of(2026,2,1),"ACTIVE");
   UUID reminderId=(UUID)finance.createRecurring(a,reminder).get("id");
   assertEquals(LocalDate.of(2026,3,1),finance.advanceRecurring(a,reminderId).get("nextExpectedDate"));
   assertThrows(ResponseStatusException.class,()->finance.createRecurring(a,reminder));
   assertTrue(finance.recurring(b).isEmpty());
   assertThrows(ResponseStatusException.class,()->finance.deleteRecurring(b,reminderId));
   finance.deleteRecurring(a,reminderId);finance.deleteGoal(a,goalId);finance.deleteBudget(a,budgetId);
  } finally {db.update("delete from audit_event where workspace_id in (?,?)",ownerA,ownerB);db.update("delete from customer_workspace where id in (?,?)",ownerA,ownerB);}
 }
}
