package com.bankingsystem;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import com.bankingsystem.SimulationRequests.*;

public interface CardProvider {
    List<Map<String,Object>> cards(UUID workspace);
    Map<String,Object> card(UUID workspace,UUID id);
    List<Map<String,Object>> activity(UUID workspace,UUID id,int page);
    Map<String,Object> control(UUID workspace,UUID id,Controls r);
}