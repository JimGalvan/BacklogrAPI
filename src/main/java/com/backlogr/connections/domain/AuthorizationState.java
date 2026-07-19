package com.backlogr.connections.domain;

import com.backlogr.accounts.domain.User;
import com.backlogr.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "authorization_states", indexes = @Index(name = "ix_authorization_state_hash", columnList = "token_hash", unique = true))
public class AuthorizationState extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    public User user;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    public Provider provider;
    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    public String tokenHash;
    @Column(name = "return_path", nullable = false, updatable = false)
    public String returnPath;
    @Column(name = "expires_at", nullable = false, updatable = false)
    public Instant expiresAt;
    @Column(name = "consumed_at")
    public Instant consumedAt;
}
