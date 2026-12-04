package com.bankingsystem;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import com.bankingsystem.SimulationRequests.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class SimulationService {
    private final WorkspaceService workspaces;
    private final OperationDirectory operations;
    private final PaymentProvider payments;
    private final TransferProvider transfers;
    private final PaymentMethodProvider methods;
    private final CardProvider cards;

    public SimulationService(WorkspaceService workspaces, OperationDirectory operations, PaymentProvider payments,
                             TransferProvider transfers, PaymentMethodProvider methods, CardProvider cards) {
        this.workspaces = workspaces;
        this.operations = operations;
        this.payments = payments;
        this.transfers = transfers;
        this.methods = methods;
        this.cards = cards;
    }

    private UUID workspace(Jwt jwt) {
        Workspace workspace = workspaces.owned(jwt);
        if ("production".equalsIgnoreCase(workspace.mode)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return workspace.id;
    }

    private boolean payment(String kind) {
        if ("PAYMENT".equals(kind)) return true;
        if ("TRANSFER".equals(kind)) return false;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }

    public List<Map<String,Object>> methods(Jwt jwt) {
        UUID workspace = workspace(jwt);
        return methods.methods(workspace);
    }

    public Map<String,Object> issueCode(Jwt jwt,UUID id) {
        UUID workspace = workspace(jwt);
        return methods.issueCode(workspace, id);
    }

    public List<Map<String,Object>> recipients(Jwt jwt) {
        UUID workspace = workspace(jwt);
        return methods.recipients(workspace);
    }

    public Map<String,Object> recipient(Jwt jwt,Recipient r) {
        UUID workspace = workspace(jwt);
        return methods.recipient(workspace, r);
    }

    public Map<String,Object> intent(Jwt jwt,Intent r) {
        UUID workspace = workspace(jwt);
        return payment(r.kind()) ? payments.createPayment(workspace, r) : transfers.createTransfer(workspace, r);
    }

    public List<Map<String,Object>> history(Jwt jwt,String kind,int page) {
        UUID workspace = workspace(jwt);
        return payment(kind) ? payments.paymentHistory(workspace, page) : transfers.transferHistory(workspace, page);
    }

    public Map<String,Object> detail(Jwt jwt,UUID id) {
        UUID workspace = workspace(jwt);
        return payment(operations.kind(workspace, id)) ? payments.paymentDetail(workspace, id) : transfers.transferDetail(workspace, id);
    }

    public Map<String,Object> transition(Jwt jwt,UUID id,String action) {
        UUID workspace = workspace(jwt);
        return payment(operations.kind(workspace, id)) ? payments.changePayment(workspace, id, action) : transfers.changeTransfer(workspace, id, action);
    }

    public List<Map<String,Object>> cards(Jwt jwt) {
        UUID workspace = workspace(jwt);
        return cards.cards(workspace);
    }

    public Map<String,Object> card(Jwt jwt,UUID id) {
        UUID workspace = workspace(jwt);
        return cards.card(workspace, id);
    }

    public List<Map<String,Object>> activity(Jwt jwt,UUID id,int page) {
        UUID workspace = workspace(jwt);
        return cards.activity(workspace, id, page);
    }

    public Map<String,Object> control(Jwt jwt,UUID id,Controls r) {
        UUID workspace = workspace(jwt);
        return cards.control(workspace, id, r);
    }
}