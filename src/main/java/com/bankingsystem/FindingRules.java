package com.bankingsystem;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

interface FindingDetector {void evaluate(UUID workspace);}
@Service
class FindingRules {
    private final JdbcTemplate db;
    private final List<FindingDetector> detectors;
    FindingRules(JdbcTemplate db,List<FindingDetector> detectors){this.db=db;this.detectors=detectors;}
    @Transactional public List<Map<String,Object>> list(UUID w,String kind,int page){
        if(page<0||page>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        detectors.forEach(rule->rule.evaluate(w));
        return db.queryForList("""
          select id,rule,explanation,severity,score,status,period_start,period_end,evidence::text as evidence,created_at
          from workspace_finding where workspace_id=? and kind=? and status<>'DISMISSED'
          order by created_at desc,id limit 20 offset ?
          """,w,kind,page*20);
    }
    @Transactional public Map<String,String> review(UUID w,UUID id,String kind,String status){
        if(status==null||!(kind.equals("INSIGHT")?Set.of("DISMISSED"):Set.of("REVIEWED","DISMISSED","CONFIRMED_BY_USER")).contains(status))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if(db.update("update workspace_finding set status=? where workspace_id=? and kind=? and id=?",status,w,kind,id)==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return Map.of("status",status);
    }
}

@Service
class LocalInsightRules implements FindingDetector {
    private final JdbcTemplate db;
    LocalInsightRules(JdbcTemplate db){this.db=db;}
    public void evaluate(UUID w){
        db.update("""
          with scope as (select ?::uuid w,date_trunc('month',current_date)::date m,current_date d),
          debits as (select p.* from assistant_postings p,scope s where workspace_id=w and direction='DEBIT'),
          comparison as (select category,sum(case when transaction_date between m and d then amount else 0 end) now_sum,
            sum(case when transaction_date between (m-interval '1 month')::date and (d-interval '1 month')::date then amount else 0 end) prior
            from debits,scope group by category),
          rules(rule,key,value,baseline,reason,severity) as (
            select 'SPENDING_INCREASE','all',sum(now_sum),sum(prior),'Completed spending exceeds the same days last month.','WARNING'
            from comparison having sum(prior)>0 and sum(now_sum)>sum(prior)
            union all select 'CATEGORY_INCREASE',category,now_sum,prior,'Category spending exceeds its prior comparison period.','INFO' from comparison where now_sum>prior and prior>0
            union all select 'BUDGET_RISK',b.category_code,c.now_sum,b.limit_amount,'Completed category spending reached 80% of the monthly limit.',
             case when c.now_sum>b.limit_amount then 'HIGH' else 'WARNING' end from monthly_budget b join comparison c on c.category=b.category_code,scope where b.workspace_id=w and start_month=m and status='ACTIVE' and now_sum>=limit_amount*0.8
            union all select 'GOAL_DUE',g.id::text,coalesce(sum(c.amount),0),g.target_amount,'An active goal is due within 30 days and contributions are below target.','WARNING' from savings_goal g left join savings_contribution c on c.goal_id=g.id and c.workspace_id=g.workspace_id,scope where g.workspace_id=w and g.status='ACTIVE' and g.target_date<=d+30 group by g.id having coalesce(sum(c.amount),0)<g.target_amount
            union all select 'NEW_REMINDER',r.id::text,r.amount,0,'An active recurring reminder was added this month.','INFO' from recurring_reminder r,scope where workspace_id=w and status='ACTIVE' and created_at::date>=m
            union all select 'UPCOMING_CONCENTRATION','week',count(*),sum(amount),'Three or more reminders are due in the next seven days.','WARNING' from recurring_reminder,scope where workspace_id=w and status='ACTIVE' and next_expected_date between d and d+7 having count(*)>=3
            union all select 'FAILED_ATTEMPTS','day',count(*),3,'At least three payment failures were recorded today.','WARNING' from demo_operation o join demo_operation_event e on e.operation_id=o.id,scope where workspace_id=w and kind='PAYMENT' and e.status='FAILED' and e.occurred_at::date=d having count(*)>=3
            union all select 'UNUSUAL_AMOUNT',t.id::text,t.amount,h.avg_amount,'A completed expense exceeds three times the average of at least three earlier expenses.','WARNING' from debits t cross join lateral(select avg(amount) avg_amount,count(*) n from debits where transaction_date<t.transaction_date) h,scope where t.transaction_date between m and d and h.n>=3 and t.amount>3*h.avg_amount
            union all select 'BALANCE_DECLINE',account_id::text,amount,amount-simulation_delta,'The current balance is below its last provider balance after simulated postings.','INFO' from account_balance,scope where workspace_id=w and simulation_delta<0
          )
          insert into workspace_finding(workspace_id,kind,rule,anchor,period_start,period_end,evidence,explanation,severity)
          select w,'INSIGHT',rule,m::text||':'||key,m,d,jsonb_build_object('value',value,'comparison',baseline),reason,severity from rules,scope
          on conflict(workspace_id,kind,rule,anchor) do update set evidence=excluded.evidence,period_end=excluded.period_end,severity=excluded.severity
          """,w);
    }
}

@Service
class LocalRiskRules implements FindingDetector {
    private final JdbcTemplate db;
    LocalRiskRules(JdbcTemplate db){this.db=db;}
    public void evaluate(UUID w){
        db.update("""
          with ops as (select * from demo_operation where workspace_id=?),
          candidates as (
           select o.*,h.prior,h.average,h.recent,h.failures,h.known from ops o cross join lateral (
             select count(*) filter(where p.status='SUCCESS') prior,avg(p.amount) filter(where p.status='SUCCESS') average,
              count(*) filter(where p.created_at>=o.created_at-interval '5 minutes') recent,
              count(*) filter(where p.status='FAILED' and p.created_at>=o.created_at-interval '1 hour') failures,
              count(*) filter(where p.recipient=o.recipient) known
             from ops p where p.created_at<o.created_at
           ) h where o.created_at>=current_date-30 and o.status<>'REVIEW'
          )
          insert into workspace_finding(workspace_id,kind,rule,anchor,period_start,period_end,evidence,explanation,severity,score,operation_id)
          select workspace_id,'RISK',r.rule,id::text,created_at::date,created_at::date,jsonb_build_object('observed',r.value,'threshold',r.threshold),
           r.reason,case when r.score>=70 then 'HIGH' else 'WARNING' end,r.score,id from candidates c cross join lateral(values
            ('LARGE_AMOUNT',prior>=3 and amount>average*3,amount,average*3,70,'Amount exceeds three times the average of at least three earlier successful operations.'),
            ('RAPID_ACTIVITY',recent>=2,recent+1,3,55,'At least three operations were started within five minutes.'),
            ('FAILED_SEQUENCE',status='FAILED' and failures>=2,failures+1,3,75,'At least three operations started within one hour have failed.'),
            ('NEW_RECIPIENT',prior>=3 and known=0,prior,3,35,'First operation with this recipient after at least three successful operations.')
          ) r(rule,triggered,value,threshold,score,reason) where r.triggered
          on conflict(workspace_id,kind,rule,anchor) do nothing
          """,w);
    }
}