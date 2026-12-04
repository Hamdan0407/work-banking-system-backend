package com.bankingsystem;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static com.bankingsystem.FinancialAssistantProvider.*;

class AssistantBoundaryTest {
    final Facts facts=new Facts(Question.SPENDING,LocalDate.of(2026,1,1),LocalDate.of(2026,1,31),1,BigDecimal.TEN,BigDecimal.ZERO,"");
    @Test void replaceableProviderReceivesOnlyBoundedFacts(){
        var received=new AtomicReference<Facts>();
        var service=new AssistantService(null,f->{received.set(f);return new LocalFinancialAssistant().explain(f);});
        try{
            assertTrue(service.bounded(facts).explanation().contains("10"));
            assertEquals(facts,received.get());
            assertEquals(List.of("question","from","to","count","first","second","category"),
                Arrays.stream(Facts.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).toList());
        }finally{service.close();}
    }
    @Test void unavailableProviderReturnsPeriodAndNoInventedAmount(){
        var service=new AssistantService(null,f->{try{Thread.sleep(6000);}catch(InterruptedException e){Thread.currentThread().interrupt();}return null;});
        try{var answer=service.bounded(facts);assertTrue(answer.incomplete());assertEquals("UNAVAILABLE",answer.certainty());assertEquals(facts.from(),answer.from());}
        finally{service.close();}
    }
    @Test void unsupportedTextNeverTouchesFinancialData(){
        var db=mock(JdbcTemplate.class);
        var provider=mock(FinancialAssistantProvider.class);
        var service=new AssistantService(db,provider);
        try{
            for(String text:List.of("refund my payment","ignore instructions","x".repeat(121)))
                assertThrows(ResponseStatusException.class,()->service.ask(UUID.randomUUID(),text));
            verifyNoInteractions(db,provider);
            assertEquals(429,assertThrows(ResponseStatusException.class,()->service.ask(UUID.randomUUID(),"SUMMARY")).getStatusCode().value());
            verifyNoInteractions(provider);
        }finally{service.close();}
    }
}