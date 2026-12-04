package com.bankingsystem;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import com.bankingsystem.SimulationRequests.*;

public interface PaymentProvider {
    Map<String,Object> createPayment(UUID workspace, Intent intent);
    List<Map<String,Object>> paymentHistory(UUID workspace, int page);
    Map<String,Object> paymentDetail(UUID workspace, UUID id);
    Map<String,Object> changePayment(UUID workspace, UUID id, String action);
}