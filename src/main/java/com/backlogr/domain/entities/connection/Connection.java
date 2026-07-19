package com.backlogr.domain.entities.connection;

import com.backlogr.domain.entities.BaseEntity;
import com.backlogr.domain.entities.user.User;
import com.backlogr.domain.enums.AuthMethod;
import com.backlogr.domain.enums.ConnectionStatus;
import com.backlogr.domain.enums.Provider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(name = "connections", uniqueConstraints = @UniqueConstraint(
        name = "uq_connection_user_provider", columnNames = {"user_id", "provider"}))
public class Connection extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    public User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    public Provider provider;

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_method", nullable = false)
    public AuthMethod authMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_status", nullable = false)
    public ConnectionStatus status;

    @Column(name = "external_account_id")
    public String externalIdentity;

    @Column(name = "access_token", columnDefinition = "TEXT", nullable = false)
    public String accessCredential;

    @Column(name = "refresh_token", columnDefinition = "TEXT")
    public String refreshCredential;

    @Column(name = "token_expiry")
    public Instant credentialExpiry;

    @Column(name = "cloud_id")
    public String legacyContextId;

    @Column(name = "provider_metadata", columnDefinition = "TEXT")
    public String providerMetadata;
}
