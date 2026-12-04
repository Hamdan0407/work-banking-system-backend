package com.bankingsystem;

import java.util.UUID;

public interface OperationDirectory {
    String kind(UUID workspace, UUID operation);
}