package com.backlogr.connections.domain.dto;

import com.backlogr.connections.domain.ConnectionStatus;

public record ConnectionTestResponse(ConnectionStatus status, boolean usable, String message) {}
