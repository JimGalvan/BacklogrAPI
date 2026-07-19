package com.backlogr.onboarding.core;

import com.backlogr.accounts.domain.User;
import com.backlogr.accounts.repository.UserRepository;
import com.backlogr.common.Result;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.ConnectionStatus;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.onboarding.domain.OnboardingResponse;
import com.backlogr.onboarding.domain.OnboardingStep;
import com.backlogr.onboarding.domain.OnboardingSummary;
import com.backlogr.sources.domain.Source;
import com.backlogr.sources.repository.SourceRepository;
import com.backlogr.tickets.domain.Ticket;
import com.backlogr.tickets.repository.TicketRepository;
import com.backlogr.workspaces.domain.Workspace;
import com.backlogr.workspaces.domain.WorkspaceMapper;
import com.backlogr.workspaces.repository.WorkspaceMemberRepository;
import com.backlogr.workspaces.repository.WorkspaceRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.UUID;

@ApplicationScoped
public class OnboardingCore {

    @Inject
    UserRepository userRepository;

    @Inject
    WorkspaceRepository workspaceRepository;

    @Inject
    WorkspaceMemberRepository workspaceMemberRepository;

    @Inject
    WorkspaceMapper workspaceMapper;

    @Inject
    ConnectionRepository connectionRepository;

    @Inject
    SourceRepository sourceRepository;

    @Inject
    TicketRepository ticketRepository;

    public Result<OnboardingResponse> getStatus(UUID userId) {
        User user = userRepository.findById(userId);
        if (user == null) {
            return Result.notFound("User not found.");
        }

        Workspace workspace = findDefaultWorkspace(userId);
        if (workspace == null) {
            return Result.notFound("Default workspace not found.");
        }

        Connection connection = connectionRepository.findByUserId(userId).stream()
                .filter(item -> item.status == ConnectionStatus.ACTIVE)
                .findFirst()
                .orElse(null);
        Source source = sourceRepository.findByWorkspaceId(workspace.id).stream()
                .findFirst()
                .orElse(null);
        Ticket ticket = ticketRepository.findByWorkspaceId(workspace.id).stream()
                .findFirst()
                .orElse(null);

        boolean completed = user.onboardingCompletedAt != null;
        OnboardingStep step = suggestedStep(completed, connection, source, ticket);
        return Result.ok(new OnboardingResponse(
                completed,
                step,
                workspaceMapper.toResponse(workspace),
                summarize(connection),
                summarize(source),
                summarize(ticket)
        ));
    }

    @Transactional
    public Result<OnboardingResponse> complete(UUID userId) {
        User user = userRepository.findById(userId);
        if (user == null) {
            return Result.notFound("User not found.");
        }
        if (user.onboardingCompletedAt == null) {
            user.onboardingCompletedAt = Instant.now();
        }
        return getStatus(userId);
    }

    private Workspace findDefaultWorkspace(UUID userId) {
        return workspaceRepository.findFirstByOwnerId(userId).orElseGet(() ->
                workspaceMemberRepository.findWorkspaceIdsByUserId(userId).stream()
                        .findFirst()
                        .flatMap(workspaceRepository::findByIdOptional)
                        .orElse(null));
    }

    private static OnboardingStep suggestedStep(
            boolean completed, Connection connection, Source source, Ticket ticket) {
        if (completed || ticket != null) return OnboardingStep.DONE;
        if (connection == null) return OnboardingStep.CONNECT;
        if (source == null) return OnboardingStep.SOURCE;
        return OnboardingStep.TICKET;
    }

    private static OnboardingSummary summarize(Connection connection) {
        if (connection == null) return null;
        String displayName = connection.externalIdentity == null || connection.externalIdentity.isBlank()
                ? connection.provider.name()
                : connection.externalIdentity;
        return new OnboardingSummary(connection.id, displayName, connection.status.name());
    }

    private static OnboardingSummary summarize(Source source) {
        if (source == null) return null;
        return new OnboardingSummary(source.id, source.name, source.status.name());
    }

    private static OnboardingSummary summarize(Ticket ticket) {
        if (ticket == null) return null;
        return new OnboardingSummary(ticket.id, ticket.ticketKey, "IMPORTED");
    }
}