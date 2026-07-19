package com.backlogr.connections.domain;

import com.backlogr.common.persistence.BaseEntity;
import com.backlogr.connections.domain.ConnectionTargetStatus;
import com.backlogr.connections.domain.ConnectionTargetType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "connection_targets", uniqueConstraints = @UniqueConstraint(
        name = "uq_connection_external_target", columnNames = {"connection_id", "external_target_id"}))
public class ConnectionTarget extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "connection_id", nullable = false, updatable = false)
    public Connection connection;

    @Column(name = "external_target_id", nullable = false, updatable = false)
    public String externalTargetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false)
    public ConnectionTargetType targetType;

    @Column(name = "display_name", nullable = false)
    public String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_status", nullable = false)
    public ConnectionTargetStatus status;

    @Column(name = "provider_metadata", columnDefinition = "TEXT")
    public String providerMetadata;
}
