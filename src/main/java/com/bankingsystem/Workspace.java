package com.bankingsystem;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_workspace", uniqueConstraints = @UniqueConstraint(columnNames = {"identity_subject", "operating_mode"}))
public class Workspace {
    @Id public UUID id;
    @Column(name = "identity_subject", nullable = false) public String subject;
    @Column(name = "operating_mode", nullable = false) public String mode;
    @Column(name = "display_name", nullable = false) public String displayName;
    @Column(name = "created_at", nullable = false) public Instant createdAt;
    protected Workspace() {}
    Workspace(String subject, String mode, String displayName) {
        this.id = UUID.randomUUID();
        this.subject = subject;
        this.mode = mode;
        this.displayName = displayName;
        this.createdAt = Instant.now();
    }
}
