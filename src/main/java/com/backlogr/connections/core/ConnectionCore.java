package com.backlogr.connections.core;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.dto.ConnectionTargetResponse;
import com.backlogr.connections.domain.dto.ConnectionResponse;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.ConnectionTarget;
import com.backlogr.accounts.domain.User;
import com.backlogr.connections.domain.AuthMethod;
import com.backlogr.connections.domain.ConnectionTargetStatus;
import com.backlogr.connections.domain.ConnectionTargetType;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderPolicy;
import com.backlogr.connections.domain.ConnectionStatus;
import com.backlogr.connections.repository.ConnectionTargetRepository;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.accounts.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ConnectionCore {
    @Inject ConnectionRepository connectionRepository;
    @Inject ConnectionTargetRepository targetRepository;
    @Inject UserRepository userRepository;

    @Transactional
    public Result<ConnectionResponse> create(UUID userId, Provider provider, AuthMethod authMethod,
                                             String externalIdentity, String accessCredential) {
        User user = userRepository.findById(userId);
        if (user == null) return Result.notFound("User not found.");
        if (connectionRepository.findByUserIdAndProvider(userId, provider).isPresent()) {
            return Result.conflict("A connection for " + provider + " already exists.");
        }
        Connection connection = new Connection();
        connection.user = user;
        connection.provider = provider;
        connection.authMethod = authMethod;
        connection.status = ConnectionStatus.ACTIVE;
        connection.externalIdentity = externalIdentity;
        connection.accessCredential = accessCredential;
        connectionRepository.persist(connection);
        connectionRepository.flush();
        return Result.created(toResponse(connection));
    }

    public Result<List<ConnectionResponse>> list(UUID userId) {
        return Result.ok(connectionRepository.findByUserId(userId).stream().map(this::toResponse).toList());
    }

    public Result<ConnectionResponse> get(UUID userId, UUID connectionId) {
        Connection connection = connectionRepository.findOwnedById(connectionId, userId).orElse(null);
        return connection == null ? Result.notFound("Connection not found.") : Result.ok(toResponse(connection));
    }

    public Result<List<ConnectionTargetResponse>> listTargets(UUID userId, UUID connectionId) {
        if (connectionRepository.findOwnedById(connectionId, userId).isEmpty()) {
            return Result.notFound("Connection not found.");
        }
        return Result.ok(targetRepository.findOwnedByConnectionId(connectionId, userId).stream()
                .map(this::toResponse).toList());
    }

    public Result<ConnectionTargetResponse> getTarget(UUID userId, UUID connectionId, UUID targetId) {
        if (connectionRepository.findOwnedById(connectionId, userId).isEmpty()) {
            return Result.notFound("Connection not found.");
        }
        ConnectionTarget target = targetRepository.findOwnedById(targetId, userId).orElse(null);
        if (target == null || !target.connection.id.equals(connectionId)) {
            return Result.notFound("Connection target not found.");
        }
        return Result.ok(toResponse(target));
    }

    @Transactional
    public Result<ConnectionTargetResponse> addTarget(UUID userId, UUID connectionId, String externalTargetId,
                                                                 ConnectionTargetType targetType, String displayName) {
        Connection connection = connectionRepository.findOwnedById(connectionId, userId).orElse(null);
        if (connection == null) return Result.notFound("Connection not found.");
        ProviderPolicy policy = connection.provider.getPolicy();
        if (!policy.supportsTargetType(targetType)) {
            return Result.badRequest("Target type " + targetType + " is not supported by " + connection.provider + ".");
        }
        if (targetRepository.countActiveByUserAndProvider(userId, connection.provider) >= policy.maxActiveTargets()) {
            return Result.conflict("Provider " + connection.provider + " allows at most "
                    + policy.maxActiveTargets() + " active target(s).");
        }
        ConnectionTarget target = new ConnectionTarget();
        target.connection = connection;
        target.externalTargetId = externalTargetId;
        target.targetType = targetType;
        target.displayName = displayName;
        target.status = ConnectionTargetStatus.ACTIVE;
        targetRepository.persist(target);
        targetRepository.flush();
        return Result.created(toResponse(target));
    }

    private ConnectionResponse toResponse(Connection connection) {
        return new ConnectionResponse(connection.id, connection.provider, connection.authMethod,
                connection.status, connection.externalIdentity, connection.credentialExpiry,
                connection.createdAt, connection.lastModifiedAt);
    }

    private ConnectionTargetResponse toResponse(ConnectionTarget target) {
        return new ConnectionTargetResponse(target.id, target.connection.id, target.externalTargetId,
                target.targetType, target.displayName, target.status);
    }
}
