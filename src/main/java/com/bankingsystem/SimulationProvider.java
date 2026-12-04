package com.bankingsystem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.bankingsystem.SimulationRequests.*;

@Component
public class SimulationProvider implements PaymentProvider, TransferProvider, PaymentMethodProvider, CardProvider, OperationDirectory {
    private final JdbcTemplate db;
    private final LedgerService ledger;
    public SimulationProvider(JdbcTemplate db, LedgerService ledger) { this.db = db; this.ledger = ledger; }

    public String kind(UUID workspace, UUID id) {
        return (String)one("select kind from demo_operation where workspace_id=? and id=?", workspace, id).get("kind");
    }
    public Map<String,Object> createPayment(UUID workspace, Intent request) { return intent(workspace, request); }
    public List<Map<String,Object>> paymentHistory(UUID workspace, int page) { return history(workspace, "PAYMENT", page); }
    public Map<String,Object> paymentDetail(UUID workspace, UUID id) { return detail(workspace, id); }
    public Map<String,Object> changePayment(UUID workspace, UUID id, String action) { return transition(workspace, id, action); }
    public Map<String,Object> createTransfer(UUID workspace, Intent request) { return intent(workspace, request); }
    public List<Map<String,Object>> transferHistory(UUID workspace, int page) { return history(workspace, "TRANSFER", page); }
    public Map<String,Object> transferDetail(UUID workspace, UUID id) { return detail(workspace, id); }
    public Map<String,Object> changeTransfer(UUID workspace, UUID id, String action) { return transition(workspace, id, action); }
    private String confirm(String scenario,String current) {
        return switch(scenario) {
            case "FAILURE","INVALID_RECIPIENT" -> "FAILED";
            case "TIMEOUT","PENDING" -> "PENDING";
            default -> "SUCCESS";
        };
    }
    private String cancel(String current) {return "CANCELLED";}
    private String refund(String current) {return "REFUNDED";}
    private String cardTransition(String current,String action) {
        return switch(action) {
            case "FREEZE" -> "FROZEN";
            case "UNFREEZE" -> "ACTIVE";
            case "LOST","STOLEN" -> action;
            case "REPLACE" -> "REPLACED";
            default -> current;
        };
    }
 private ResponseStatusException error(int code){return new ResponseStatusException(HttpStatus.valueOf(code),"Simulation request unavailable");}
 private Map<String,Object> one(String query,Object...args){
    var rows=db.queryForList(query,args);if(rows.size()!=1)throw error(404);return rows.getFirst();
 }
 private boolean validMoney(BigDecimal n){return n!=null && n.signum()>0 && n.scale()<=2 && n.precision()-n.scale()<=12;}
 private void activeAccount(UUID w,UUID id){
    one("select a.id from connected_account a join bank_connection c on c.id=a.connection_id and c.workspace_id=a.workspace_id where a.id=? and a.workspace_id=? and c.status='ACTIVE' and c.consent_expires_at>now() and a.currency='INR'",id,w);
 }
 public List<Map<String,Object>> methods(UUID workspace){
    return db.queryForList("select a.id,a.name,b.amount from connected_account a join account_balance b on b.account_id=a.id and b.workspace_id=a.workspace_id join bank_connection c on c.id=a.connection_id and c.workspace_id=a.workspace_id where a.workspace_id=? and c.status='ACTIVE' and c.consent_expires_at>now() order by a.name",workspace);
 }
 public Map<String,Object> issueCode(UUID workspace,UUID id){
    UUID w=workspace;activeAccount(w,id);return db.queryForMap("insert into demo_receive(account_id,code) values(?,?) on conflict(account_id) do update set account_id=excluded.account_id returning code",id,UUID.randomUUID());
 }
 public List<Map<String,Object>> recipients(UUID workspace){
    return db.queryForList("select id,label,(destination is not null) as transfer from demo_recipient where workspace_id=? order by label",workspace);
 }
 public Map<String,Object> recipient(UUID workspace,Recipient r){
    UUID w=workspace,target=r.destination();
    if(r.label()==null||r.label().isBlank()||r.label().length()>80||target!=null&&r.receiveCode()!=null)throw error(400);
    if(target!=null)activeAccount(w,target);
    if(r.receiveCode()!=null)target=(UUID)one("select account_id from demo_receive where code=?",r.receiveCode()).get("account_id");
    UUID id=UUID.randomUUID();
    if(db.update("insert into demo_recipient values(?,?,?,?) on conflict do nothing",id,w,r.label().strip(),target)!=1)throw error(409);
    return Map.of("id",id);
 }
 private Map<String,Object> intent(UUID workspace,Intent r){
    UUID w=workspace;
    if(r.requestKey()==null||!validMoney(r.amount())||!"INR".equals(r.currency())||!Set.of("PAYMENT","TRANSFER").contains(Objects.toString(r.kind(),""))||
       !Set.of("SUCCESS","PENDING","FAILURE","INVALID_RECIPIENT","TIMEOUT").contains(Objects.toString(r.scenario(),""))||r.note()!=null&&r.note().length()>160)throw error(400);
    activeAccount(w,r.source());
    Object destination=one("select destination from demo_recipient where workspace_id=? and id=?",w,r.recipient()).get("destination");
    if((destination!=null)!=r.kind().equals("TRANSFER")||r.source().equals(destination))throw error(400);
    String note=Objects.toString(r.note(),"");
    UUID id=UUID.randomUUID();
    int inserted=db.update("insert into demo_operation(id,workspace_id,request_key,kind,source,recipient,amount,currency,note,scenario,status) values(?,?,?,?,?,?,?,?,?,?,'REVIEW') on conflict(workspace_id,request_key) do nothing",id,w,r.requestKey(),r.kind(),r.source(),r.recipient(),r.amount(),"INR",note,r.scenario());
    if(inserted==1)event(id,"REVIEW");
    var rows=db.queryForList("select id,status from demo_operation where workspace_id=? and request_key=? and kind=? and source=? and recipient=? and amount=? and note=? and scenario=?",w,r.requestKey(),r.kind(),r.source(),r.recipient(),r.amount(),note,r.scenario());
    if(rows.isEmpty())throw error(409);return rows.getFirst();
 }
 private void event(UUID id,String status){db.update("insert into demo_operation_event(operation_id,status) values(?,?)",id,status);}
 private List<Map<String,Object>> history(UUID workspace,String kind,int page){
    if(page<0||page>100000||!Set.of("PAYMENT","TRANSFER").contains(kind))throw error(400);
    return db.queryForList("select id,kind,amount,currency,note,status,created_at from demo_operation where workspace_id=? and kind=? order by created_at desc,id limit 20 offset ?",workspace,kind,page*20);
 }
 private Map<String,Object> detail(UUID workspace,UUID id){
    var row=one("select id,kind,amount,currency,status,note,source,recipient from demo_operation where workspace_id=? and id=?",workspace,id);
    row.put("events",db.queryForList("select status,occurred_at from demo_operation_event where operation_id=? order by id",id));return row;
 }
 private Map<String,Object> transition(UUID workspace,UUID id,String action){
    UUID w=workspace;
    var op=one("select o.*,r.destination,r.label from demo_operation o join demo_recipient r on r.id=o.recipient and r.workspace_id=o.workspace_id where o.id=? and o.workspace_id=? for update of o",id,w);
    String current=(String)op.get("status"),kind=(String)op.get("kind"),next;
    boolean refund=action.equals("refund");
    if(refund&&kind.equals("PAYMENT")&&current.equals("REFUNDED")||action.equals("cancel")&&current.equals("CANCELLED")||action.equals("confirm")&&Set.of("SUCCESS","FAILED","PENDING").contains(current))return Map.of("id",id,"status",current);
    if(action.equals("confirm")&&current.equals("REVIEW"))next=confirm((String)op.get("scenario"),current);
    else if(action.equals("cancel")&&Set.of("PENDING","REVIEW").contains(current))next=cancel(current);
    else if(refund&&kind.equals("PAYMENT")&&current.equals("SUCCESS"))next=refund(current);
    else throw error(409);
    if(next.equals("SUCCESS")||refund){
       UUID source=(UUID)op.get("source"),target=(UUID)op.get("destination");
       var balances=db.queryForList("select b.account_id,b.amount,b.workspace_id,c.status,c.consent_expires_at>now() as consent from account_balance b join connected_account a on a.id=b.account_id and a.workspace_id=b.workspace_id join bank_connection c on c.id=a.connection_id and c.workspace_id=a.workspace_id where b.account_id in (?,?) order by b.account_id for update of b,c",source,target);
       var accounts=new HashMap<Object,Map<String,Object>>();for(var b:balances)accounts.put(b.get("account_id"),b);
       BigDecimal amount=(BigDecimal)op.get("amount");
       if(!accounts.containsKey(source)||!w.equals(accounts.get(source).get("workspace_id"))||target!=null&&!accounts.containsKey(target))throw error(404);
       if(accounts.values().stream().anyMatch(b->!"ACTIVE".equals(b.get("status"))||!Boolean.TRUE.equals(b.get("consent"))))throw error(409);
       if(!refund&&((BigDecimal)accounts.get(source).get("amount")).compareTo(amount)<0)next="FAILED";
       else {
          String category=kind.equals("TRANSFER")?"TRANSFER":"OTHER";
          post(w,source,id,amount,refund?"CREDIT":"DEBIT",category,(String)op.get("label"),refund?"Demo refund":"Demo "+kind);
          if(target!=null)post((UUID)accounts.get(target).get("workspace_id"),target,id,amount,"CREDIT","TRANSFER","Demo transfer","Incoming demo transfer");
       }
    }
    db.update("update demo_operation set status=? where id=?",next,id);event(id,next);return Map.of("id",id,"status",next);
 }
 private void post(UUID w,UUID account,UUID op,BigDecimal amount,String direction,String category,String merchant,String description){
    ledger.postSimulation(w,account,op,direction,amount);
    BigDecimal delta=direction.equals("DEBIT")?amount.negate():amount;
    db.update("update account_balance set amount=amount+?,simulation_delta=simulation_delta+?,updated_at=now() where account_id=? and workspace_id=?",delta,delta,account,w);
    db.update("insert into bank_transaction(id,workspace_id,account_id,provider,provider_transaction_id,amount,currency,direction,merchant,description,transaction_date,pending,category_code) values(?,?,?,'LOCAL_SIMULATION',?,?,'INR',?,?,?,current_date,false,?)",UUID.randomUUID(),w,account,op+":"+direction,amount,direction,merchant,description,category);
 }
 private void issue(UUID w,String kind){
    UUID id=UUID.randomUUID();String suffix=String.format(Locale.ROOT,"%04d",Math.floorMod(id.hashCode(),10000));
    if(db.update("insert into demo_card(id,workspace_id,kind,last_four,expiry,status,spending_limit) values(?,?,?,?,?,'ACTIVE',?) on conflict do nothing",id,w,kind,suffix,LocalDate.now().plusYears(3).withDayOfMonth(1),kind.equals("CREDIT")?50000:20000)==1)cardEvent(id,"ISSUED");
 }
 private void cardEvent(UUID id,String action){db.update("insert into demo_card_event(card_id,action) values(?,?)",id,action);}
 public List<Map<String,Object>> cards(UUID workspace){
    UUID w=workspace;issue(w,"DEBIT");issue(w,"CREDIT");
    return db.queryForList("select *, 'AURUM DEMO' as brand,0 as spending from demo_card where workspace_id=? and status<>'REPLACED' order by kind",w);
 }
 public Map<String,Object> card(UUID workspace,UUID id){
    return one("select *, 'AURUM DEMO' as brand,0 as spending from demo_card where id=? and workspace_id=?",id,workspace);
 }
 public List<Map<String,Object>> activity(UUID workspace,UUID id,int page){
    card(workspace,id);if(page<0||page>100000)throw error(400);
    return db.queryForList("select action,occurred_at from demo_card_event where card_id=? order by id desc limit 20 offset ?",id,page*20);
 }
 public Map<String,Object> control(UUID workspace,UUID id,Controls r){
    UUID w=workspace;var card=one("select * from demo_card where workspace_id=? and id=? for update",w,id);
    if(!Boolean.TRUE.equals(r.confirmed())||r.action()==null)throw error(400);
    String current=(String)card.get("status"),action=r.action();
    boolean ok=switch(action){
       case "FREEZE" -> current.equals("ACTIVE");case "UNFREEZE" -> current.equals("FROZEN");
       case "REPLACE" -> Set.of("LOST","STOLEN").contains(current);
       case "LOST","STOLEN","CONTROLS" -> Set.of("ACTIVE","FROZEN").contains(current);default -> false;
    };
    if(!ok)throw error(409);
    if(action.equals("CONTROLS")){
       if(!validMoney(r.limit())||r.online()==null||r.contactless()==null||r.international()==null)throw error(400);
       db.update("update demo_card set spending_limit=?,online=?,contactless=?,international=? where id=?",r.limit(),r.online(),r.contactless(),r.international(),id);
    } else db.update("update demo_card set status=? where id=?",cardTransition(current,action),id);
    cardEvent(id,action);if(action.equals("REPLACE"))issue(w,(String)card.get("kind"));return Map.of("action",action);
 }
}
