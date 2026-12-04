package com.bankingsystem;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import com.bankingsystem.SimulationRequests.*;

public interface PaymentMethodProvider {
    List<Map<String,Object>> methods(UUID workspace);
    Map<String,Object> issueCode(UUID workspace,UUID id);
    List<Map<String,Object>> recipients(UUID workspace);
    Map<String,Object> recipient(UUID workspace,Recipient r);
}