package com.bankingsystem;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import jakarta.annotation.PreDestroy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static com.bankingsystem.FinancialAssistantProvider.*;

@Service
class AssistantService {
    private final JdbcTemplate db;
    private final FinancialAssistantProvider provider;
    private final ExecutorService pool=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(12),new ThreadPoolExecutor.AbortPolicy());
    AssistantService(JdbcTemplate db,FinancialAssistantProvider provider){this.db=db;this.provider=provider;}
    @PreDestroy void close(){pool.shutdownNow();}
    Answer ask(UUID workspace,String input){
        if(input==null||input.length()>120)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Question q=Arrays.stream(Question.values()).filter(x->x.prompt.equalsIgnoreCase(input.strip())||x.name().equals(input)).findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Unsupported question"));
        int permitted=db.update("""
          insert into assistant_quota values(?,date_trunc('minute',now()),1)
          on conflict(workspace_id) do update set minute=excluded.minute,
          requests=case when assistant_quota.minute=excluded.minute then assistant_quota.requests+1 else 1 end
          where assistant_quota.minute<>excluded.minute or assistant_quota.requests<20
          """,workspace);
        if(permitted==0)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Kolkata")),start=today.withDayOfMonth(1);
        String sql=switch(q){
            case SPENDING,SUMMARY -> "select count(*) n,coalesce(sum(amount) filter(where direction='CREDIT'),0) income,coalesce(sum(amount) filter(where direction='DEBIT'),0) expense from assistant_postings where workspace_id=? and transaction_date between ? and ?";
            case BUDGET -> """
              select count(*) n,coalesce(sum(limit_amount),0) income,coalesce((select sum(amount) from assistant_postings p where p.workspace_id=b.workspace_id and category='FOOD' and direction='DEBIT' and transaction_date between b.start_month and ?),0) expense
              from monthly_budget b where workspace_id=? and category_code='FOOD' and status='ACTIVE' and start_month=? group by workspace_id,start_month
              """;
            case SAVINGS -> "select count(*) n,coalesce(sum(amount),0) income,0::numeric expense from savings_contribution where workspace_id=? and (created_at at time zone 'Asia/Kolkata')::date between ? and ?";
            case RECURRING -> "select count(*) n,coalesce(sum(amount),0) income,0::numeric expense from recurring_reminder where workspace_id=? and status='ACTIVE' and next_expected_date between ? and ?";
            case CHANGE,CATEGORY -> """
              select count(*) n,category, sum(case when transaction_date>=? then amount else -amount end) income,0::numeric expense
              from assistant_postings where workspace_id=? and direction='DEBIT' and (transaction_date between ? and ? or transaction_date between ? and ?)
              group by category order by income desc,category limit 1
              """;
        };
        LocalDate end=today;
        Object[] args={workspace,start,end};
        if(q==Question.BUDGET)args=new Object[]{today,workspace,start};
        if(q==Question.RECURRING){start=today;end=today.plusDays(7);args=new Object[]{workspace,start,end};}
        if(q==Question.CHANGE||q==Question.CATEGORY)args=new Object[]{start,workspace,start,end,start.minusMonths(1),end.minusMonths(1)};
        var rows=db.queryForList(sql,args);
        Map<String,Object> row=rows.isEmpty()?Map.of():rows.getFirst();
        BigDecimal income=(BigDecimal)row.getOrDefault("income",BigDecimal.ZERO),expense=(BigDecimal)row.getOrDefault("expense",BigDecimal.ZERO);
        boolean expenses=q==Question.BUDGET||q==Question.SPENDING;
        return bounded(new Facts(q,start,end,((Number)row.getOrDefault("n",0)).intValue(),expenses?expense:income,
            q==Question.BUDGET?income:q==Question.SUMMARY?expense:BigDecimal.ZERO,(String)row.getOrDefault("category","")));
    }
    Answer bounded(Facts facts){
        Future<Answer> task=null;
        try{task=pool.submit(()->provider.explain(facts));return task.get(2,TimeUnit.SECONDS);}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(TimeoutException|ExecutionException|RejectedExecutionException unavailable){}
        finally{if(task!=null&&!task.isDone())task.cancel(true);}
        return new Answer(facts.question().name(),"Assistant temporarily unavailable.",facts.from(),facts.to(),"INR",facts.question().source,"UNAVAILABLE",true);
    }
}