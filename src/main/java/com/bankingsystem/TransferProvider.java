package com.bankingsystem;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import com.bankingsystem.SimulationRequests.*;

public interface TransferProvider {
    Map<String,Object> createTransfer(UUID workspace, Intent intent);
    List<Map<String,Object>> transferHistory(UUID workspace, int page);
    Map<String,Object> transferDetail(UUID workspace, UUID id);
    Map<String,Object> changeTransfer(UUID workspace, UUID id, String action);
}