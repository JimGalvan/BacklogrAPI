package com.backlogr.tickets.core;

import com.backlogr.workspaces.core.BaseCore;
import com.backlogr.connections.core.AuthTokenManager;
import com.backlogr.connections.core.ProviderCore;
import com.backlogr.connections.providers.ProviderAdapterResolver;
import com.backlogr.connections.providers.WorkItemProviderAdapter;
import com.backlogr.tickets.core.TicketUrlParser.ParsedTicketUrl;
import com.backlogr.tickets.domain.Ticket;
import com.backlogr.connections.domain.Connection;
import com.backlogr.tickets.domain.dto.TicketImportRequest;
import com.backlogr.tickets.domain.dto.TicketAggregateResponse;
import com.backlogr.tickets.domain.dto.TicketCommentResponse;
import com.backlogr.tickets.domain.dto.TicketWithComments;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.AuthTokens;
import com.backlogr.tickets.domain.TicketComment;
import com.backlogr.tickets.domain.TicketData;
import com.backlogr.tickets.providers.ProviderService;
import com.backlogr.tickets.providers.ProviderServiceResolver;
import com.backlogr.tickets.domain.TicketDataMapper;
import com.backlogr.tickets.domain.TicketMapper;
import com.backlogr.tickets.repository.TicketRepository;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.common.Result;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class TicketCore extends BaseCore {

    private static final Logger logger = Logger.getLogger(TicketCore.class);

    @Inject
    TicketRepository ticketRepository;

    @Inject
    ConnectionRepository connectionRepository;

    @Inject
    AuthTokenManager authTokenManager;

    @Inject
    ProviderServiceResolver providerServiceResolver;

    @Inject
    ProviderAdapterResolver providerAdapterResolver;

    @Inject
    ProviderCore providerCore;

    @Inject
    TicketMapper ticketMapper;

    @Inject
    TicketDataMapper ticketDataMapper;
    @Inject
    Principal principal;

    @Transactional
    public Result<TicketAggregateResponse> importTicket(UUID userId, UUID workspaceId, TicketImportRequest request) {
        Result<Void> guard = requireWorkspaceMember(userId, workspaceId);
        if (!guard.isSuccess()) return guard.asError();

        ParsedTicketUrl parsed = TicketUrlParser.parse(request.url()).orElse(null);
        if (parsed == null) {
            return Result.badRequest("Unrecognised ticket URL. Supported: GitHub Issues and Jira.");
        }

        Provider ticketProvider = parsed.getProvider();
        Result<Void> availability = providerCore.requireAvailable(ticketProvider);
        if (!availability.isSuccess()) return availability.asError();
        if (ticketRepository.existsByTicketKeyAndWorkspaceId(parsed.getKey(), workspaceId)) {
            return Result.conflict("Ticket " + parsed.getKey() + " has already been imported into this workspace.");
        }

        Connection connection = connectionRepository
                .findByUserIdAndProvider(userId, ticketProvider)
                .orElse(null);
        if (connection == null) {
            return Result.badRequest("No " + ticketProvider + " account connected. Please connect your account first.");
        }

        Result<TicketData> fetchResult = fetchTicketData(connection, ticketProvider, parsed.getKey());
        if (!fetchResult.isSuccess()) return fetchResult.asError();

        TicketData data = fetchResult.getValue();
        Ticket ticket = new Ticket();
        ticket.ticketKey = parsed.getKey();
        ticket.workspaceId = workspaceId;
        ticket.importedBy = userId;
        ticket.projectKey = parsed.getProjectKey();
        ticket.externalUrl = request.url().strip();
        ticket.title = data.title();
        ticket.externalCreatedAt = data.externalCreatedAt();
        ticket.provider = ticketProvider;
        ticketRepository.persist(ticket);

        return Result.created(ticketDataMapper.toResponse(ticket, data));
    }

    @Transactional
    public Result<TicketAggregateResponse> getTicket(UUID userId, UUID workspaceId, String ticketKey) {
        logger.infof("Fetching ticket %s in workspace %s for user %s", ticketKey, workspaceId, userId);

        Result<Void> guard = requireWorkspaceMember(userId, workspaceId);
        if (!guard.isSuccess()) return guard.asError();

        Result<Ticket> ticketResult = resolveTicket(ticketKey, workspaceId);
        if (!ticketResult.isSuccess()) {
            logger.warnf("Ticket %s not found in workspace %s", ticketKey, workspaceId);
            return ticketResult.asError();
        }

        Ticket ticket = ticketResult.getValue();

        Connection connection = connectionRepository
                .findByUserIdAndProvider(userId, ticket.getProvider())
                .orElse(null);
        if (connection == null) return Result.notFound("Connection not found");

        Result<TicketData> dataResult = fetchTicketData(connection, ticket.getProvider(), ticket.ticketKey);
        if (!dataResult.isSuccess()) {
            logger.errorf("Failed to fetch ticket %s from provider %s: %s", ticketKey, ticket.provider, dataResult.getMessage());
            return dataResult.asError();
        }

        logger.infof("Successfully fetched ticket %s from %s", ticketKey, ticket.provider);
        return Result.ok(ticketDataMapper.toResponse(ticket, dataResult.getValue()));
    }

    public Result<List<TicketAggregateResponse>> getTickets(UUID userId, UUID workspaceId, boolean mine) {
        Result<Void> guard = requireWorkspaceMember(userId, workspaceId);
        if (!guard.isSuccess()) return guard.asError();

        List<Ticket> tickets = mine
                ? ticketRepository.findByWorkspaceIdAndImportedBy(workspaceId, userId)
                : ticketRepository.findByWorkspaceId(workspaceId);

        return Result.ok(ticketMapper.toResponseList(tickets));
    }

    public Result<List<TicketCommentResponse>> getTicketComments(UUID userId, UUID workspaceId, String ticketKey) {
        Result<Void> guard = requireWorkspaceMember(userId, workspaceId);
        if (!guard.isSuccess()) return guard.asError();

        Result<Ticket> ticketResult = resolveTicket(ticketKey, workspaceId);
        if (!ticketResult.isSuccess()) return ticketResult.asError();

        Ticket ticket = ticketResult.getValue();

        Connection connection = connectionRepository
                .findByUserIdAndProvider(userId, ticket.getProvider())
                .orElse(null);
        if (connection == null) return Result.notFound("Connection not found");

        Result<List<TicketComment>> commentsResult =
                fetchTicketComments(connection, ticket.getProvider(), ticket.ticketKey);
        if (!commentsResult.isSuccess()) return commentsResult.asError();

        List<TicketCommentResponse> response = commentsResult.getValue().stream()
                .map(comment -> new TicketCommentResponse(
                        comment.id(),
                        comment.authorEmail(),
                        comment.authorName(),
                        comment.body(),
                        comment.media(),
                        comment.createdAt(),
                        comment.updatedAt()
                ))
                .toList();

        return Result.ok(response);
    }

    /**
     * Aggregates a ticket together with its comments. If the ticket cannot be
     * fetched the failure is propagated; if only the comments fail the ticket is
     * still returned with an empty comment list (description-only callers degrade gracefully).
     */
    public Result<TicketWithComments> getTicketWithComments(UUID userId, UUID workspaceId, String ticketKey) {
        Result<TicketAggregateResponse> ticketResult = getTicket(userId, workspaceId, ticketKey);
        if (!ticketResult.isSuccess()) return ticketResult.asError();

        Result<List<TicketCommentResponse>> commentsResult = getTicketComments(userId, workspaceId, ticketKey);
        List<TicketCommentResponse> comments = commentsResult.isSuccess()
                ? commentsResult.getValue()
                : List.of();

        if (!commentsResult.isSuccess()) {
            logger.warnf("Could not fetch comments for ticket %s — proceeding with description only: %s",
                    ticketKey, commentsResult.getMessage());
        }

        return Result.ok(new TicketWithComments(ticketResult.getValue(), comments));
    }

    @Transactional
    public Result<Void> deleteTicket(UUID userId, UUID workspaceId, String ticketKey) {
        Result<Void> guard = requireWorkspaceMember(userId, workspaceId);
        if (!guard.isSuccess()) return guard.asError();

        Result<Ticket> ticketResult = resolveTicket(ticketKey, workspaceId);
        if (!ticketResult.isSuccess()) return ticketResult.asError();

        ticketRepository.delete(ticketResult.getValue());
        return Result.ok(null);
    }

    private Result<TicketData> fetchTicketData(Connection connection, Provider provider, String externalId) {
        WorkItemProviderAdapter adapter = providerAdapterResolver
                .resolve(provider, WorkItemProviderAdapter.class)
                .orElse(null);
        if (adapter != null) return adapter.fetchWorkItem(connection, externalId);

        ProviderService providerService = providerServiceResolver.resolve(provider).orElse(null);
        if (providerService == null) {
            return Result.badRequest("No ticket integration is available for provider: " + provider);
        }
        Result<AuthTokens> tokenResult = authTokenManager.resolveToken(connection, providerService);
        if (!tokenResult.isSuccess()) {
            return Result.badRequest(provider + " session expired. Please reconnect your account.");
        }
        AuthTokens tokens = tokenResult.getValue();
        connection.accessCredential = tokens.accessToken();
        connection.refreshCredential = tokens.refreshToken();
        connection.credentialExpiry = tokens.tokenExpiry();
        return providerService.fetch(externalId, connection.legacyContextId, tokens.accessToken());
    }

    private Result<List<TicketComment>> fetchTicketComments(
            Connection connection, Provider provider, String externalId) {
        WorkItemProviderAdapter adapter = providerAdapterResolver
                .resolve(provider, WorkItemProviderAdapter.class)
                .orElse(null);
        if (adapter != null) return adapter.fetchComments(connection, externalId);

        ProviderService providerService = providerServiceResolver.resolve(provider).orElse(null);
        if (providerService == null) return Result.notFound("Provider client not found");
        Result<AuthTokens> tokenResult = authTokenManager.resolveToken(connection, providerService);
        if (!tokenResult.isSuccess()) {
            return Result.badRequest(provider + " session expired. Please reconnect your account.");
        }
        AuthTokens tokens = tokenResult.getValue();
        connection.accessCredential = tokens.accessToken();
        connection.refreshCredential = tokens.refreshToken();
        connection.credentialExpiry = tokens.tokenExpiry();
        return providerService.fetchComments(externalId, connection.legacyContextId, tokens.accessToken());
    }
    private Result<Ticket> resolveTicket(String ticketKey, UUID workspaceId) {
        return ticketRepository.findByTicketKeyAndWorkspaceId(ticketKey, workspaceId)
                .map(Result::ok)
                .orElseGet(() -> Result.notFound("Ticket " + ticketKey + " not found in this workspace."));
    }
}
