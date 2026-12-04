package com.bankingsystem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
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
public class FinancialManagementService {
 private final JdbcTemplate db;
 private final WorkspaceService workspaces;
 public FinancialManagementService(JdbcTemplate db, WorkspaceService workspaces) {this.db=db;this.workspaces=workspaces;}
 private UUID owner(Jwt jwt) {return workspaces.owned(jwt).id;}
 private ResponseStatusException invalid() {return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid financial request");}
 private ResponseStatusException missing() {return new ResponseStatusException(HttpStatus.NOT_FOUND,"Item unavailable");}
 private void positive(BigDecimal amount) {if(amount==null || amount.signum()<=0 || amount.scale()>2 || amount.compareTo(new BigDecimal("9999999999999999.99"))>0) throw invalid();}
 private LocalDate date(Object value) {return value instanceof java.sql.Date sql ? sql.toLocalDate() : (LocalDate)value;}
 private void categoryCode(String code) {if(code==null || db.queryForObject("select count(*) from transaction_category where code=?",Integer.class,code)!=1) throw invalid();}
 private void status(String value,String... allowed) {if(value==null || !java.util.Arrays.asList(allowed).contains(value)) throw invalid();}
 private void ownedRow(String table,UUID owner,UUID id) {
   if(db.queryForObject("select count(*) from "+table+" where id=? and workspace_id=?",Integer.class,id,owner)!=1) throw missing();
 }
 public List<Map<String,Object>> categories(Jwt jwt) {owner(jwt);return db.queryForList("select code,label from transaction_category order by label");}
 public Map<String,Object> transactions(Jwt jwt,String search,UUID accountId,String category,String direction,Boolean pending,
  LocalDate from,LocalDate to,BigDecimal min,BigDecimal max,String sort,String order,int page,int size) {
  UUID owner=owner(jwt);
  if(page<0||size<1||size>100||page>100000||search!=null&&search.length()>100||
      from!=null&&to!=null&&from.isAfter(to)||min!=null&&min.signum()<0||max!=null&&max.signum()<0||
      min!=null&&max!=null&&min.compareTo(max)>0||min!=null&&min.scale()>2||max!=null&&max.scale()>2) throw invalid();
  if(category!=null) categoryCode(category);
  if(direction!=null) status(direction,"DEBIT","CREDIT");
  if(!List.of("date","amount").contains(sort)||!List.of("asc","desc").contains(order)) throw invalid();
  if(accountId!=null) ownedRow("connected_account",owner,accountId);
  String base=" from bank_transaction t join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id "+
    "join bank_connection c on c.id=a.connection_id and c.workspace_id=t.workspace_id "+
    "left join transaction_category_override o on o.workspace_id=t.workspace_id and o.transaction_id=t.id "+
    "where t.workspace_id=? and c.status='ACTIVE'";
  List<Object> args=new ArrayList<>();args.add(owner);
  if(accountId!=null){base+=" and t.account_id=?";args.add(accountId);}
  if(category!=null){base+=" and coalesce(o.category_code,t.category_code,'UNCATEGORIZED')=?";args.add(category);}
  if(direction!=null){base+=" and t.direction=?";args.add(direction);}
  if(pending!=null){base+=" and t.pending=?";args.add(pending);}
  if(from!=null){base+=" and t.transaction_date>=?";args.add(from);}
  if(to!=null){base+=" and t.transaction_date<=?";args.add(to);}
  if(min!=null){base+=" and t.amount>=?";args.add(min);}
  if(max!=null){base+=" and t.amount<=?";args.add(max);}
  if(search!=null&&!search.isBlank()){base+=" and (t.merchant ilike ? or t.description ilike ? or t.provider_transaction_id ilike ?)";
   String pattern="%"+search.strip().replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%";
   base=base.replace(" ilike ?"," ilike ? escape '\\'"); args.add(pattern);args.add(pattern);args.add(pattern);}
  long count=db.queryForObject("select count(*)"+base,Long.class,args.toArray());
  String column=sort.equals("date")?"t.transaction_date":"t.amount";
  var paged=new ArrayList<>(args);paged.add(size);paged.add(page*size);
  List<Map<String,Object>> rows=db.queryForList("select t.id,t.account_id as \"accountId\",t.provider_transaction_id as \"reference\",t.merchant,t.description,t.amount,t.currency,t.direction,t.transaction_date as \"date\",t.pending,coalesce(o.category_code,t.category_code,'UNCATEGORIZED') as category"+base+
    " order by "+column+" "+order+",t.id limit ? offset ?",paged.toArray());
  return Map.of("items",rows,"total",count,"page",page,"size",size);
 }
 @Transactional public Map<String,Object> category(Jwt jwt,UUID id,FinancialManagementController.CategoryRequest body) {
   UUID owner=owner(jwt); if(body==null)throw invalid();categoryCode(body.category());ownedRow("bank_transaction",owner,id);
   db.update("insert into transaction_category_override(workspace_id,transaction_id,category_code) values(?,?,?) on conflict(workspace_id,transaction_id) do update set category_code=excluded.category_code,updated_at=now()",owner,id,body.category());
   return Map.of("transactionId",id,"category",body.category());
 }
 private LocalDate[] dates(String period,LocalDate from,LocalDate to) {
  LocalDate month=LocalDate.now().withDayOfMonth(1);
  return switch(period) {
   case "CURRENT_MONTH" -> new LocalDate[]{month,month.plusMonths(1).minusDays(1)};
   case "PREVIOUS_MONTH" -> new LocalDate[]{month.minusMonths(1),month.minusDays(1)};
   case "LAST_3_MONTHS" -> new LocalDate[]{month.minusMonths(2),month.plusMonths(1).minusDays(1)};
   case "LAST_6_MONTHS" -> new LocalDate[]{month.minusMonths(5),month.plusMonths(1).minusDays(1)};
   case "CUSTOM" -> {if(from==null||to==null||from.isAfter(to)||ChronoUnit.DAYS.between(from,to)>366)throw invalid();yield new LocalDate[]{from,to};}
   default -> throw invalid();
  };
 }
 private Map<String,Object> totals(UUID owner,LocalDate from,LocalDate to) {
  String query="""
   select coalesce(sum(case when not t.pending and t.direction='CREDIT' and coalesce(o.category_code,t.category_code,'UNCATEGORIZED')<>'TRANSFER' then t.amount else 0 end),0) as income,
    coalesce(sum(case when not t.pending and t.direction='DEBIT' and coalesce(o.category_code,t.category_code,'UNCATEGORIZED')<>'TRANSFER' then t.amount else 0 end),0) as expenses,
    coalesce(sum(case when t.pending then t.amount else 0 end),0) as pending
   from reportable_bank_transaction t join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id
   join bank_connection c on c.id=a.connection_id and c.workspace_id=t.workspace_id
   left join transaction_category_override o on o.workspace_id=t.workspace_id and o.transaction_id=t.id
   where t.workspace_id=? and c.status='ACTIVE' and t.transaction_date between ? and ?
   """;
  return db.queryForMap(query,owner,from,to);
 }
 public Map<String,Object> summary(Jwt jwt,String period,LocalDate from,LocalDate to) {
  UUID owner=owner(jwt);LocalDate[] range=dates(period,from,to);
  Map<String,Object> current=totals(owner,range[0],range[1]);
  long days=ChronoUnit.DAYS.between(range[0],range[1])+1;
  Map<String,Object> previous=totals(owner,range[0].minusDays(days),range[0].minusDays(1));
  BigDecimal balance=db.queryForObject("select coalesce(sum(b.amount),0) from account_balance b join connected_account a on a.id=b.account_id and a.workspace_id=b.workspace_id join bank_connection c on c.id=a.connection_id and c.workspace_id=a.workspace_id where b.workspace_id=? and c.status='ACTIVE' and b.currency='INR'",BigDecimal.class,owner);
  BigDecimal income=(BigDecimal)current.get("income"),expenses=(BigDecimal)current.get("expenses");
  Map<String,Object> result=new HashMap<>();result.put("currency","INR");result.put("from",range[0]);result.put("to",range[1]);
  result.put("totalBalance",balance);result.put("income",income);result.put("expenses",expenses);result.put("netCashFlow",income.subtract(expenses));
  result.put("pendingTotal",current.get("pending"));result.put("previousIncome",previous.get("income"));result.put("previousExpenses",previous.get("expenses"));
  result.put("spendingByCategory",db.queryForList("""
   select coalesce(o.category_code,t.category_code,'UNCATEGORIZED') as category,sum(t.amount) as amount
   from reportable_bank_transaction t join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id
   join bank_connection c on c.id=a.connection_id and c.workspace_id=t.workspace_id
   left join transaction_category_override o on o.workspace_id=t.workspace_id and o.transaction_id=t.id
   where t.workspace_id=? and c.status='ACTIVE' and t.direction='DEBIT' and not t.pending
     and coalesce(o.category_code,t.category_code,'UNCATEGORIZED')<>'TRANSFER' and t.transaction_date between ? and ?
   group by 1 order by amount desc
   """,owner,range[0],range[1]));
  result.put("monthlyTotals",db.queryForList("""
   select to_char(date_trunc('month',t.transaction_date),'YYYY-MM') as month,
    coalesce(sum(case when t.direction='CREDIT' then t.amount else 0 end),0) as income,
    coalesce(sum(case when t.direction='DEBIT' then t.amount else 0 end),0) as expenses
   from reportable_bank_transaction t join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id
   join bank_connection c on c.id=a.connection_id and c.workspace_id=t.workspace_id
   left join transaction_category_override o on o.workspace_id=t.workspace_id and o.transaction_id=t.id
   where t.workspace_id=? and c.status='ACTIVE' and not t.pending
    and coalesce(o.category_code,t.category_code,'UNCATEGORIZED')<>'TRANSFER' and t.transaction_date between ? and ?
   group by 1 order by 1
   """,owner,range[0],range[1]));
  result.put("accountTotals",db.queryForList("""
   select a.id as "accountId",a.name as "accountName",
    coalesce(sum(case when t.direction='CREDIT' then t.amount else 0 end),0) as income,
    coalesce(sum(case when t.direction='DEBIT' then t.amount else 0 end),0) as expenses
   from connected_account a join bank_connection c on c.id=a.connection_id and c.workspace_id=a.workspace_id
   left join reportable_bank_transaction t on t.account_id=a.id and t.workspace_id=a.workspace_id and not t.pending
    and t.transaction_date between ? and ? and coalesce((select o.category_code from transaction_category_override o
     where o.workspace_id=t.workspace_id and o.transaction_id=t.id),t.category_code,'UNCATEGORIZED')<>'TRANSFER'
   where a.workspace_id=? and c.status='ACTIVE' group by a.id,a.name order by a.name
   """,range[0],range[1],owner));
  return result;
 }
 public Map<String,Object> insights(Jwt jwt,String period,LocalDate from,LocalDate to) {
  UUID owner=owner(jwt);Map<String,Object> result=new HashMap<>(summary(jwt,period,from,to));
  result.put("budgets",budgets(jwt));result.put("goals",goals(jwt));result.put("upcoming",recurring(jwt));
  result.put("topMerchants",db.queryForList("""
   select t.merchant,sum(t.amount) as amount from reportable_bank_transaction t
   join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id
   join bank_connection c on c.id=a.connection_id and c.workspace_id=t.workspace_id
   where t.workspace_id=? and c.status='ACTIVE' and t.direction='DEBIT' and not t.pending and t.merchant is not null
    and t.transaction_date between ? and ?
   group by t.merchant order by amount desc limit 5
   """,owner,result.get("from"),result.get("to")));
  List<String> recommendations=new ArrayList<>();
  for(Map<String,Object> budget:(List<Map<String,Object>>)result.get("budgets")) {
   if(!"ACTIVE".equals(budget.get("status")))continue;
   BigDecimal spent=(BigDecimal)budget.get("spent"),limit=(BigDecimal)budget.get("limitAmount");
   if(spent.compareTo(limit)>=0) recommendations.add(budget.get("category")+" budget exceeded.");
   else if(spent.multiply(BigDecimal.TEN).compareTo(limit.multiply(BigDecimal.valueOf(8)))>=0)
    recommendations.add(budget.get("category")+" budget is close to its limit.");
  }
  LocalDate soon=LocalDate.now().plusDays(7);
  if(((List<Map<String,Object>>)result.get("upcoming")).stream().anyMatch(r -> "ACTIVE".equals(r.get("status"))
   && !date(r.get("nextExpectedDate")).isAfter(soon))) recommendations.add("A recurring payment reminder is due soon.");
  result.put("recommendations",recommendations);
  result.put("largestExpenses",db.queryForList("""
   select t.merchant,t.description,t.amount,t.transaction_date as date from reportable_bank_transaction t
   join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id
   join bank_connection c on c.id=a.connection_id and c.workspace_id=t.workspace_id
   left join transaction_category_override o on o.workspace_id=t.workspace_id and o.transaction_id=t.id
   where t.workspace_id=? and c.status='ACTIVE' and t.direction='DEBIT' and not t.pending
    and coalesce(o.category_code,t.category_code,'UNCATEGORIZED')<>'TRANSFER'
    and t.transaction_date between ? and ? order by t.amount desc,t.id limit 5
   """,owner,result.get("from"),result.get("to")));
  return result;
 }
 public List<Map<String,Object>> budgets(Jwt jwt) {
  UUID owner=owner(jwt);
  List<Map<String,Object>> rows=db.queryForList("""
   select b.id,b.category_code as category,b.start_month as \"startMonth\",b.limit_amount as \"limitAmount\",b.currency,b.status,
   coalesce((select sum(t.amount) from reportable_bank_transaction t
    join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id
    join bank_connection c on c.id=a.connection_id and c.workspace_id=t.workspace_id
    left join transaction_category_override o on o.workspace_id=t.workspace_id and o.transaction_id=t.id
    where t.workspace_id=b.workspace_id and c.status='ACTIVE' and t.direction='DEBIT' and not t.pending
    and coalesce(o.category_code,t.category_code,'UNCATEGORIZED')=b.category_code
    and t.transaction_date>=b.start_month and t.transaction_date<b.start_month+interval '1 month'),0) as spent
   from monthly_budget b where b.workspace_id=? order by b.start_month desc,b.category_code
   """,owner);
  for(Map<String,Object> row:rows) {
   BigDecimal spent=(BigDecimal)row.get("spent"),limit=(BigDecimal)row.get("limitAmount");
   int percent=spent.multiply(BigDecimal.valueOf(100)).divide(limit,0,RoundingMode.HALF_UP).intValue();
   row.put("remaining",limit.subtract(spent).max(BigDecimal.ZERO));row.put("percentUsed",percent);
   row.put("progressState",percent>=100?"EXCEEDED":percent>=80?"NEAR_LIMIT":"ON_TRACK");
  }
  return rows;
 }
 @Transactional public Map<String,Object> createBudget(Jwt jwt,FinancialManagementController.BudgetRequest body) {
  UUID owner=owner(jwt);if(body==null||body.startMonth()==null||body.startMonth().getDayOfMonth()!=1)throw invalid();
  categoryCode(body.category());if(body.category().equals("TRANSFER")||body.category().equals("INCOME"))throw invalid();positive(body.limitAmount());
  UUID id=UUID.randomUUID();String state=body.status()==null?"ACTIVE":body.status();status(state,"ACTIVE","PAUSED","ARCHIVED");
  try {db.update("insert into monthly_budget(id,workspace_id,category_code,start_month,limit_amount,status) values(?,?,?,?,?,?)",id,owner,body.category(),body.startMonth(),body.limitAmount(),state);}
  catch(org.springframework.dao.DuplicateKeyException duplicate){throw new ResponseStatusException(HttpStatus.CONFLICT,"Active budget already exists");}
  return Map.of("id",id,"category",body.category(),"limitAmount",body.limitAmount(),"status",state);
 }
 @Transactional public Map<String,Object> updateBudget(Jwt jwt,UUID id,FinancialManagementController.BudgetRequest body) {
  UUID owner=owner(jwt);ownedRow("monthly_budget",owner,id);if(body==null||body.startMonth()==null||body.startMonth().getDayOfMonth()!=1)throw invalid();
  categoryCode(body.category());if(body.category().equals("TRANSFER")||body.category().equals("INCOME"))throw invalid();positive(body.limitAmount());status(body.status(),"ACTIVE","PAUSED","ARCHIVED");
  try {db.update("update monthly_budget set category_code=?,start_month=?,limit_amount=?,status=?,updated_at=now() where id=? and workspace_id=?",
   body.category(),body.startMonth(),body.limitAmount(),body.status(),id,owner);}
  catch(org.springframework.dao.DuplicateKeyException duplicate){throw new ResponseStatusException(HttpStatus.CONFLICT,"Active budget already exists");}
  return Map.of("id",id,"status",body.status());
 }
 @Transactional public void deleteBudget(Jwt jwt,UUID id){if(db.update("delete from monthly_budget where id=? and workspace_id=?",id,owner(jwt))==0)throw missing();}
 public List<Map<String,Object>> goals(Jwt jwt) {
  List<Map<String,Object>> rows=db.queryForList("""
  select g.id,g.name,g.description,g.target_amount as \"targetAmount\",g.target_date as \"targetDate\",g.currency,g.status,
   coalesce((select sum(x.amount) from savings_contribution x where x.goal_id=g.id and x.workspace_id=g.workspace_id),0) as \"currentAmount\"
  from savings_goal g where g.workspace_id=? order by g.created_at desc
  """,owner(jwt));
  for(Map<String,Object> row:rows){
   BigDecimal current=(BigDecimal)row.get("currentAmount"),target=(BigDecimal)row.get("targetAmount");
   row.put("remaining",target.subtract(current).max(BigDecimal.ZERO));
   row.put("percentComplete",current.multiply(BigDecimal.valueOf(100)).divide(target,0,RoundingMode.HALF_UP).intValue());
   LocalDate due=date(row.get("targetDate"));
   if(due!=null){long months=Math.max(1,ChronoUnit.MONTHS.between(LocalDate.now().withDayOfMonth(1),due.withDayOfMonth(1)));
    row.put("suggestedMonthly",target.subtract(current).max(BigDecimal.ZERO).divide(BigDecimal.valueOf(months),2,RoundingMode.CEILING));}
  }
  return rows;
 }
 public List<Map<String,Object>> contributions(Jwt jwt,UUID goalId){UUID owner=owner(jwt);ownedRow("savings_goal",owner,goalId);
  return db.queryForList("select id,amount,note,created_at as \"createdAt\" from savings_contribution where workspace_id=? and goal_id=? order by created_at desc",owner,goalId);}
 @Transactional public Map<String,Object> createGoal(Jwt jwt,FinancialManagementController.GoalRequest body){
  UUID owner=owner(jwt);validateGoal(body);UUID id=UUID.randomUUID();String state=body.status()==null?"ACTIVE":body.status();status(state,"ACTIVE","PAUSED","COMPLETE","ARCHIVED");
  db.update("insert into savings_goal(id,workspace_id,name,description,target_amount,target_date,status) values(?,?,?,?,?,?,?)",id,owner,body.name().strip(),body.description(),body.targetAmount(),body.targetDate(),state);
  return Map.of("id",id,"name",body.name().strip(),"status",state);
 }
 private void validateGoal(FinancialManagementController.GoalRequest body){if(body==null||body.name()==null||body.name().isBlank()||body.name().length()>100||body.description()!=null&&body.description().length()>500)throw invalid();positive(body.targetAmount());}
 @Transactional public Map<String,Object> updateGoal(Jwt jwt,UUID id,FinancialManagementController.GoalRequest body){
  UUID owner=owner(jwt);ownedRow("savings_goal",owner,id);validateGoal(body);status(body.status(),"ACTIVE","PAUSED","COMPLETE","ARCHIVED");
  BigDecimal saved=db.queryForObject("select coalesce(sum(amount),0) from savings_contribution where workspace_id=? and goal_id=?",BigDecimal.class,owner,id);
  if(body.targetAmount().compareTo(saved)<0)throw invalid();
  db.update("update savings_goal set name=?,description=?,target_amount=?,target_date=?,status=?,updated_at=now() where id=? and workspace_id=?",
   body.name().strip(),body.description(),body.targetAmount(),body.targetDate(),body.status(),id,owner);return Map.of("id",id,"status",body.status());
 }
 @Transactional public void deleteGoal(Jwt jwt,UUID id){if(db.update("delete from savings_goal where id=? and workspace_id=?",id,owner(jwt))==0)throw missing();}
 @Transactional public Map<String,Object> contribute(Jwt jwt,UUID id,FinancialManagementController.ContributionRequest body){
  UUID owner=owner(jwt);ownedRow("savings_goal",owner,id);if(body==null||body.note()!=null&&body.note().length()>255)throw invalid();positive(body.amount());
  BigDecimal target=db.queryForObject("select target_amount from savings_goal where id=? and workspace_id=? for update",BigDecimal.class,id,owner);
  BigDecimal saved=db.queryForObject("select coalesce(sum(amount),0) from savings_contribution where workspace_id=? and goal_id=?",BigDecimal.class,owner,id);
  if(saved.add(body.amount()).compareTo(target)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Contribution exceeds target");
  UUID contribution=UUID.randomUUID();db.update("insert into savings_contribution(id,workspace_id,goal_id,amount,note) values(?,?,?,?,?)",contribution,owner,id,body.amount(),body.note());
  if(saved.add(body.amount()).compareTo(target)==0)db.update("update savings_goal set status='COMPLETE',updated_at=now() where id=? and workspace_id=?",id,owner);
  return Map.of("id",contribution,"goalId",id,"amount",body.amount());
 }
 @Transactional public void removeContribution(Jwt jwt,UUID id,UUID contribution){UUID owner=owner(jwt);ownedRow("savings_goal",owner,id);
  if(db.update("delete from savings_contribution where id=? and goal_id=? and workspace_id=?",contribution,id,owner)==0)throw missing();
  db.update("update savings_goal set status='ACTIVE',updated_at=now() where id=? and workspace_id=? and status='COMPLETE'",id,owner);
 }
 public List<Map<String,Object>> recurring(Jwt jwt){return db.queryForList("select id,source_transaction_id as \"sourceTransactionId\",merchant,amount,currency,category_code as category,frequency,next_expected_date as \"nextExpectedDate\",status from recurring_reminder where workspace_id=? order by next_expected_date",owner(jwt));}
 private LocalDate advance(LocalDate day,String frequency){return switch(frequency){
  case "WEEKLY" -> day.plusWeeks(1);case "MONTHLY" -> day.plusMonths(1);
  case "QUARTERLY" -> day.plusMonths(3);case "YEARLY" -> day.plusYears(1);default -> throw invalid();};}
 @Transactional public Map<String,Object> advanceRecurring(Jwt jwt,UUID id){UUID owner=owner(jwt);ownedRow("recurring_reminder",owner,id);
  Map<String,Object> row=db.queryForMap("select frequency,next_expected_date as date,status from recurring_reminder where id=? and workspace_id=? for update",id,owner);
  if(!"ACTIVE".equals(row.get("status")))throw invalid();
  LocalDate next=advance(date(row.get("date")),(String)row.get("frequency"));
  db.update("update recurring_reminder set next_expected_date=?,updated_at=now() where id=? and workspace_id=?",next,id,owner);
  return Map.of("id",id,"nextExpectedDate",next);
 }
 private void validateReminder(UUID owner,FinancialManagementController.ReminderRequest body){
  if(body==null||body.merchant()==null||body.merchant().isBlank()||body.merchant().length()>120||body.nextExpectedDate()==null)throw invalid();
  positive(body.amount());status(body.frequency(),"WEEKLY","MONTHLY","QUARTERLY","YEARLY");status(body.status(),"ACTIVE","PAUSED","ARCHIVED");
  if(body.category()!=null)categoryCode(body.category());if(body.sourceTransactionId()!=null)ownedRow("bank_transaction",owner,body.sourceTransactionId());
 }
 @Transactional public Map<String,Object> createRecurring(Jwt jwt,FinancialManagementController.ReminderRequest body){UUID owner=owner(jwt);validateReminder(owner,body);UUID id=UUID.randomUUID();
  try{db.update("insert into recurring_reminder(id,workspace_id,source_transaction_id,merchant,amount,category_code,frequency,next_expected_date,status) values(?,?,?,?,?,?,?,?,?)",
   id,owner,body.sourceTransactionId(),body.merchant().strip(),body.amount(),body.category(),body.frequency(),body.nextExpectedDate(),body.status());}
  catch(org.springframework.dao.DuplicateKeyException duplicate){throw new ResponseStatusException(HttpStatus.CONFLICT,"Reminder already exists");}
  return Map.of("id",id,"merchant",body.merchant().strip(),"status",body.status());}
 @Transactional public Map<String,Object> updateRecurring(Jwt jwt,UUID id,FinancialManagementController.ReminderRequest body){UUID owner=owner(jwt);ownedRow("recurring_reminder",owner,id);validateReminder(owner,body);
  db.update("update recurring_reminder set source_transaction_id=?,merchant=?,amount=?,category_code=?,frequency=?,next_expected_date=?,status=?,updated_at=now() where id=? and workspace_id=?",
   body.sourceTransactionId(),body.merchant().strip(),body.amount(),body.category(),body.frequency(),body.nextExpectedDate(),body.status(),id,owner);
  return Map.of("id",id,"status",body.status());}
 @Transactional public void deleteRecurring(Jwt jwt,UUID id){if(db.update("delete from recurring_reminder where id=? and workspace_id=?",id,owner(jwt))==0)throw missing();}
}
