package com.backlogr.connections.domain;

public enum ConnectionStatus {
    ACTIVE,
    EXPIRED,
    REVOKED,
    SUSPENDED,
    PENDING_APPROVAL,
    INSUFFICIENT_PERMISSIONS,
    ERROR
}
