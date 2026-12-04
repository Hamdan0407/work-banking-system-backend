package com.bankingsystem;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.bankingsystem.SimulationRequests.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class ProviderRoutingTest {
    final PaymentProvider payments = mock(PaymentProvider.class);
    final TransferProvider transfers = mock(TransferProvider.class);
    final CardProvider cards = mock(CardProvider.class);
    final PaymentMethodProvider methods = mock(PaymentMethodProvider.class);
    final OperationDirectory directory = mock(OperationDirectory.class);
    final WorkspaceService owners = mock(WorkspaceService.class);
    final SimulationController controller = new SimulationController(
        new SimulationService(owners, directory, payments, transfers, methods, cards));
    final UUID w = UUID.randomUUID(), id = UUID.randomUUID();
    final Jwt jwt = mock(Jwt.class);
    ProviderRoutingTest() {
        Workspace workspace = new Workspace();
        workspace.id = w;
        workspace.mode = "SIMULATION";
        when(owners.owned(jwt)).thenReturn(workspace);
    }
    @Test void controllerDependsOnlyOnService() {
        assertEquals(List.of(SimulationService.class), Arrays.stream(SimulationController.class.getDeclaredFields())
            .map(java.lang.reflect.Field::getType).toList());
    }
    @Test void paymentAdapterCanBeSubstituted() {
        var input = intent("PAYMENT");
        Map<String,Object> receipt = Map.of("id",id,"status","STUB");
        when(payments.createPayment(w,input)).thenReturn(receipt);
        when(directory.kind(w,id)).thenReturn("PAYMENT");
        assertSame(receipt,controller.intent(jwt,input));
        controller.history(jwt,"PAYMENT",1); verify(payments).paymentHistory(w,1);
        controller.detail(jwt,id); verify(payments).paymentDetail(w,id);
        for(String action:List.of("confirm","refund","cancel")) {
            controller.transition(jwt,id,action); verify(payments).changePayment(w,id,action);
        }
        verifyNoInteractions(transfers);
    }
    @Test void transferAdapterHandlesLifecycle() {
        var input=intent("TRANSFER");
        when(directory.kind(w,id)).thenReturn("TRANSFER");
        controller.intent(jwt,input); verify(transfers).createTransfer(w,input);
        controller.history(jwt,"TRANSFER",1); verify(transfers).transferHistory(w,1);
        controller.detail(jwt,id); verify(transfers).transferDetail(w,id);
        for(String action:List.of("confirm","cancel")) {
            controller.transition(jwt,id,action); verify(transfers).changeTransfer(w,id,action);
        }
        verifyNoInteractions(payments);
    }
    @Test void cardAndMethodAdaptersReceiveScopedCommands() {
        controller.methods(jwt); verify(methods).methods(w);
        var recipient = new Recipient("Demo",null,null);
        controller.recipient(jwt,recipient); verify(methods).recipient(w,recipient);
        controller.issueCode(jwt,id); verify(methods).issueCode(w,id);
        controller.recipients(jwt); verify(methods).recipients(w);
        controller.cards(jwt); verify(cards).cards(w);
        controller.card(jwt,id); verify(cards).card(w,id);
        controller.activity(jwt,id,0); verify(cards).activity(w,id,0);
        for(String action:List.of("CONTROLS","FREEZE","UNFREEZE","LOST","STOLEN","REPLACE")) {
            var command=new Controls(action,true,java.math.BigDecimal.TEN,true,false,false);
            controller.control(jwt,id,command); verify(cards).control(w,id,command);
        }
    }
    private Intent intent(String kind) {
        return new Intent(id,kind,id,id,java.math.BigDecimal.ONE,"INR","","SUCCESS");
    }
}