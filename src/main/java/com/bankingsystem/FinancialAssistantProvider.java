package com.bankingsystem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

public interface FinancialAssistantProvider {
    enum Question {
        SPENDING("How much did I spend this month?", "Completed transactions"),
        CATEGORY("What category increased the most?", "Categorized transactions"),
        BUDGET("How close am I to my food budget?", "Active food budget and completed expenses"),
        SAVINGS("How much did I save this month?", "Savings goal contribution records"),
        RECURRING("What recurring payments are due soon?", "Active reminders"),
        CHANGE("Why did my spending increase?", "Categorized transactions"),
        SUMMARY("Summarize my finances for this month.", "Completed transactions");
        final String prompt, source;
        Question(String prompt,String source){this.prompt=prompt;this.source=source;}
    }
    record Facts(Question question,LocalDate from,LocalDate to,int count,BigDecimal first,BigDecimal second,String category){}
    record Answer(String intent,String explanation,LocalDate from,LocalDate to,String currency,String source,String certainty,boolean incomplete){}
    Answer explain(Facts facts);
}

@Component
class LocalFinancialAssistant implements FinancialAssistantProvider {
    public Answer explain(Facts f){
        String message=f.count()==0?"There are no matching local records for this period.":switch(f.question()){
            case SPENDING -> "Completed expenses total ₹"+f.first()+".";
            case CATEGORY,CHANGE -> f.first().signum()>0 ? f.category()+" had the largest increase in recorded spending: ₹"+f.first()+" compared with the same days last month." : "No category shows an increase in recorded spending.";
            case BUDGET -> "You have spent ₹"+f.first()+" against a food budget of ₹"+f.second()+".";
            case SAVINGS -> "You tracked ₹"+f.first()+" in savings contributions. Consider reviewing the remaining amount on your goals.";
            case RECURRING -> f.count()+" active reminders are due within seven days, totaling ₹"+f.first()+".";
            case SUMMARY -> "Recorded income is ₹"+f.first()+" and completed expenses are ₹"+f.second()+".";
        };
        return new Answer(f.question().name(),message,f.from(),f.to(),"INR",f.question().source,
            f.count()==0?"INSUFFICIENT_DATA":"RECORDED_DEMO_DATA",f.count()==0);
    }
}