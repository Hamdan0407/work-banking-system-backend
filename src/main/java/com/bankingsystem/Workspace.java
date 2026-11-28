package com.bankingsystem;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_workspace", uniqueConstraints = @UniqueConstraint(columnNames = {"identity_issuer", "identity_subject", "operating_mode"}))
public class Workspace {
    @Id public UUID id;
    @Column(name = "identity_subject", nullable = false) public String subject;
    @Column(name = "identity_issuer", nullable = false) public String issuer;
    @Column(name = "operating_mode", nullable = false) public String mode;
    @Column(name = "display_name", nullable = false) public String displayName;
    @Column(name = "created_at", nullable = false) public Instant createdAt;
    @Column(name = "updated_at", nullable = false) public Instant updatedAt;
    @Column(name = "onboarding_status", nullable = false) public String onboardingStatus;
    @Column(name = "email_notifications", nullable = false) public boolean emailNotifications;
    protected Workspace() {}
    Workspace(String issuer, String subject, String mode, String displayName) {
        this.id = UUID.randomUUID();
        this.issuer = issuer;
        this.subject = subject;
        this.mode = mode;
        this.displayName = displayName;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
        this.onboardingStatus = "NEW";
        this.emailNotifications = true;
    }
}
