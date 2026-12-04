package com.bankingsystem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/finance")
public class FinancialManagementController {
 private final FinancialManagementService finance;
 public FinancialManagementController(FinancialManagementService finance) { this.finance=finance; }
 public record CategoryRequest(String category) {}
 public record BudgetRequest(String category, LocalDate startMonth, BigDecimal limitAmount, String status) {}
 public record GoalRequest(String name, String description, BigDecimal targetAmount, LocalDate targetDate, String status) {}
 public record ContributionRequest(BigDecimal amount, String note) {}
 public record ReminderRequest(UUID sourceTransactionId,String merchant,BigDecimal amount,String category,String frequency,LocalDate nextExpectedDate,String status) {}
 @GetMapping("/categories") public List<Map<String,Object>> categories(@AuthenticationPrincipal Jwt jwt) { return finance.categories(jwt); }
 @GetMapping("/transactions") public Map<String,Object> transactions(@AuthenticationPrincipal Jwt jwt,
   @RequestParam(required=false) String search,@RequestParam(required=false) UUID accountId,@RequestParam(required=false) String category,
   @RequestParam(required=false) String direction,@RequestParam(required=false) Boolean pending,
   @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,
   @RequestParam(required=false) BigDecimal minAmount,@RequestParam(required=false) BigDecimal maxAmount,
   @RequestParam(defaultValue="date") String sort,@RequestParam(defaultValue="desc") String order,
   @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
   return finance.transactions(jwt,search,accountId,category,direction,pending,from,to,minAmount,maxAmount,sort,order,page,size);
 }
 @PatchMapping("/transactions/{id}/category") public Map<String,Object> category(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestBody CategoryRequest body) {return finance.category(jwt,id,body);}
 @GetMapping("/summary") public Map<String,Object> summary(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="CURRENT_MONTH") String period,
   @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to) {return finance.summary(jwt,period,from,to);}
 @GetMapping("/insights") public Map<String,Object> insights(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="CURRENT_MONTH") String period,
  @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to) {return finance.insights(jwt,period,from,to);}
 @GetMapping("/budgets") public List<Map<String,Object>> budgets(@AuthenticationPrincipal Jwt jwt) {return finance.budgets(jwt);}
 @PostMapping("/budgets") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> createBudget(@AuthenticationPrincipal Jwt jwt,@RequestBody BudgetRequest body) {return finance.createBudget(jwt,body);}
 @PatchMapping("/budgets/{id}") public Map<String,Object> updateBudget(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestBody BudgetRequest body) {return finance.updateBudget(jwt,id,body);}
 @DeleteMapping("/budgets/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteBudget(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {finance.deleteBudget(jwt,id);}
 @GetMapping("/goals") public List<Map<String,Object>> goals(@AuthenticationPrincipal Jwt jwt) {return finance.goals(jwt);}
 @PostMapping("/goals") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> createGoal(@AuthenticationPrincipal Jwt jwt,@RequestBody GoalRequest body) {return finance.createGoal(jwt,body);}
 @PatchMapping("/goals/{id}") public Map<String,Object> updateGoal(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestBody GoalRequest body) {return finance.updateGoal(jwt,id,body);}
 @DeleteMapping("/goals/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteGoal(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {finance.deleteGoal(jwt,id);}
 @PostMapping("/goals/{id}/contributions") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> contribute(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestBody ContributionRequest body) {return finance.contribute(jwt,id,body);}
 @GetMapping("/goals/{id}/contributions") public List<Map<String,Object>> contributions(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {return finance.contributions(jwt,id);}
 @DeleteMapping("/goals/{id}/contributions/{contributionId}") @ResponseStatus(HttpStatus.NO_CONTENT) public void removeContribution(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable UUID contributionId) {finance.removeContribution(jwt,id,contributionId);}
 @GetMapping("/recurring") public List<Map<String,Object>> recurring(@AuthenticationPrincipal Jwt jwt) {return finance.recurring(jwt);}
 @PostMapping("/recurring") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> createRecurring(@AuthenticationPrincipal Jwt jwt,@RequestBody ReminderRequest body) {return finance.createRecurring(jwt,body);}
 @PatchMapping("/recurring/{id}") public Map<String,Object> updateRecurring(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestBody ReminderRequest body) {return finance.updateRecurring(jwt,id,body);}
 @PostMapping("/recurring/{id}/advance") public Map<String,Object> advanceRecurring(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {return finance.advanceRecurring(jwt,id);}
 @DeleteMapping("/recurring/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteRecurring(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {finance.deleteRecurring(jwt,id);}
}
