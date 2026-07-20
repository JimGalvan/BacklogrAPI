package com.backlogr.connections.providers.github;

import com.backlogr.accounts.domain.User;
import com.backlogr.accounts.repository.UserRepository;
import com.backlogr.common.Result;
import com.backlogr.connections.config.GitHubAppConfiguration;
import com.backlogr.connections.domain.AuthMethod;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.ConnectionStatus;
import com.backlogr.connections.domain.ConnectionTarget;
import com.backlogr.connections.domain.ConnectionTargetStatus;
import com.backlogr.connections.domain.ConnectionTargetType;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.dto.AuthorizationCallbackResponse;
import com.backlogr.connections.domain.dto.ConnectionResponse;
import com.backlogr.connections.domain.dto.ConnectionTargetResponse;
import com.backlogr.connections.domain.dto.ConnectionTestResponse;
import com.backlogr.connections.providers.AuthorizationProviderAdapter;
import com.backlogr.connections.providers.CredentialTestingProviderAdapter;
import com.backlogr.connections.providers.WorkItemProviderAdapter;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.connections.repository.ConnectionTargetRepository;
import com.backlogr.tickets.domain.TicketComment;
import com.backlogr.tickets.domain.TicketData;
import com.backlogr.tickets.domain.RichTextContent;
import com.backlogr.tickets.domain.TicketStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GitHub App adapter. It owns GitHub-specific authorization, installation credentials,
 * and work-item mapping so the application core only depends on provider capabilities.
 */
@ApplicationScoped
public class GitHubConnectionAdapter implements AuthorizationProviderAdapter,
        CredentialTestingProviderAdapter, WorkItemProviderAdapter {

    private static final Pattern ISSUE_ID = Pattern.compile("^([^:]+):([^#]+)#(\\d+)$");

    @Inject GitHubAppConfiguration configuration;
    @Inject GitHubAppService gitHub;
    @Inject UserRepository userRepository;
    @Inject ConnectionRepository connectionRepository;
    @Inject ConnectionTargetRepository targetRepository;
    @Inject ObjectMapper objectMapper;

    @Override
    public Provider provider() {
        return Provider.GITHUB;
    }

    @Override
    public String buildAuthorizationUrl(String stateToken) {
        return configuration.webUrl() + "/apps/" + encode(configuration.slug())
                + "/installations/new?state=" + encode(stateToken);
    }

    @Override
    public Result<AuthorizationCallbackResponse> completeAuthorization(
            UUID userId, String returnPath, Map<String, String> callbackParameters) {
        String setupAction = callbackParameters.get("setup_action");
        if (callbackParameters.get("error") != null || "cancel".equalsIgnoreCase(setupAction)) {
            return Result.badRequest("GitHub authorization was cancelled.");
        }
        long installationId;
        try {
            installationId = Long.parseLong(callbackParameters.get("installation_id"));
        } catch (Exception e) {
            return Result.unprocessableEntity("GitHub installation is pending approval or was not completed.");
        }
        try {
            GitHubApiClient.Installation installation =
                    gitHub.authorize(callbackParameters.get("code"), installationId);
            return Result.ok(upsert(userId, returnPath, installation));
        } catch (GitHubAppService.ProviderException e) {
            return Result.error(e.status(), e.getMessage());
        }
    }

    @Override
    public Result<ConnectionTestResponse> test(Connection connection) {
        ConnectionTarget target = targetRepository.findActiveByConnectionId(connection.id).orElse(null);
        if (target == null) return Result.conflict("The GitHub connection has no active installation.");
        try {
            gitHub.test(Long.parseLong(target.externalTargetId));
            connection.status = ConnectionStatus.ACTIVE;
            target.status = ConnectionTargetStatus.ACTIVE;
            return Result.ok(new ConnectionTestResponse(connection.status, true, "GitHub connection is active."));
        } catch (GitHubAppService.ProviderException e) {
            connection.status = switch (e.status()) {
                case 401, 404 -> ConnectionStatus.REVOKED;
                case 403 -> ConnectionStatus.INSUFFICIENT_PERMISSIONS;
                case 409 -> ConnectionStatus.SUSPENDED;
                default -> ConnectionStatus.ERROR;
            };
            target.status = connection.status == ConnectionStatus.SUSPENDED
                    ? ConnectionTargetStatus.SUSPENDED : ConnectionTargetStatus.REVOKED;
            return Result.error(e.status(), e.getMessage());
        }
    }

    @Override
    public Result<TicketData> fetchWorkItem(Connection connection, String externalId) {
        IssueLocator locator = parseIssueId(externalId);
        if (locator == null) return Result.badRequest("The GitHub issue identifier is invalid.");
        ConnectionTarget target = activeTarget(connection);
        if (target == null) return Result.conflict("The GitHub connection has no active installation.");
        try {
            GitHubApiClient.Issue issue = gitHub.getIssue(
                    Long.parseLong(target.externalTargetId), locator.owner(), locator.repository(), locator.number());
            if (issue.pullRequest() != null && !issue.pullRequest().isNull()) {
                return Result.badRequest("Pull requests cannot be imported as tickets. Use a GitHub Issue URL.");
            }
            String assignee = issue.assignees() != null && !issue.assignees().isEmpty()
                    ? issue.assignees().getFirst().login()
                    : issue.assignee() == null ? null : issue.assignee().login();
            List<String> labels = issue.labels() == null
                    ? List.of()
                    : issue.labels().stream().map(GitHubApiClient.Label::name).toList();
            return Result.ok(new TicketData(
                    externalId,
                    issue.title(),
                    RichTextContent.adf(toDocument(issue.body())),
                    "closed".equalsIgnoreCase(issue.state()) ? TicketStatus.DONE : TicketStatus.TODO,
                    null,
                    assignee,
                    null,
                    labels,
                    issue.createdAt()));
        } catch (GitHubAppService.ProviderException e) {
            return Result.error(e.status(), e.getMessage());
        }
    }

    @Override
    public Result<List<TicketComment>> fetchComments(Connection connection, String externalId) {
        IssueLocator locator = parseIssueId(externalId);
        if (locator == null) return Result.badRequest("The GitHub issue identifier is invalid.");
        ConnectionTarget target = activeTarget(connection);
        if (target == null) return Result.conflict("The GitHub connection has no active installation.");
        try {
            List<TicketComment> comments = gitHub.getIssueComments(
                            Long.parseLong(target.externalTargetId), locator.owner(), locator.repository(), locator.number())
                    .stream()
                    .map(comment -> new TicketComment(
                            Long.toString(comment.id()),
                            null,
                            comment.user() == null ? "Unknown GitHub user" : comment.user().login(),
                            RichTextContent.adf(toDocument(comment.body())),
                            comment.createdAt(),
                            comment.updatedAt()))
                    .toList();
            return Result.ok(comments);
        } catch (GitHubAppService.ProviderException e) {
            return Result.error(e.status(), e.getMessage());
        }
    }

    private ConnectionTarget activeTarget(Connection connection) {
        return connection == null ? null : targetRepository.findActiveByConnectionId(connection.id).orElse(null);
    }

    private static IssueLocator parseIssueId(String externalId) {
        if (externalId == null) return null;
        Matcher matcher = ISSUE_ID.matcher(externalId);
        if (!matcher.matches()) return null;
        try {
            return new IssueLocator(matcher.group(1), matcher.group(2), Long.parseLong(matcher.group(3)));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private JsonNode toDocument(String markdown) {
        ObjectNode document = objectMapper.createObjectNode();
        document.put("type", "doc");
        document.put("version", 1);
        ArrayNode content = document.putArray("content");
        if (markdown == null || markdown.isBlank()) return document;
        for (String line : markdown.split("\\R", -1)) {
            ObjectNode paragraph = content.addObject();
            paragraph.put("type", "paragraph");
            ArrayNode paragraphContent = paragraph.putArray("content");
            if (!line.isEmpty()) {
                ObjectNode text = paragraphContent.addObject();
                text.put("type", "text");
                text.put("text", line);
            }
        }
        return document;
    }

    private AuthorizationCallbackResponse upsert(
            UUID userId, String returnPath, GitHubApiClient.Installation installation) {
        User user = userRepository.findById(userId);
        Connection connection = connectionRepository.findByUserIdAndProvider(userId, Provider.GITHUB)
                .orElse(null);
        boolean isNew = connection == null;
        if (isNew) {
            connection = new Connection();
            connection.user = user;
            connection.provider = Provider.GITHUB;
            connection.authMethod = AuthMethod.APP_INSTALLATION;
        }
        connection.status = ConnectionStatus.ACTIVE;
        connection.externalIdentity = installation.account().login();
        connection.accessCredential = null;
        connection.refreshCredential = null;
        connection.credentialExpiry = null;
        connection.providerMetadata = "{\"repositorySelection\":\"" + installation.repositorySelection() + "\"}";
        if (isNew) connectionRepository.persist(connection);
        for (ConnectionTarget old : targetRepository.findOwnedByConnectionId(connection.id, userId)) {
            old.status = ConnectionTargetStatus.INACTIVE;
        }
        ConnectionTarget target = targetRepository
                .findByConnectionAndExternalId(connection.id, Long.toString(installation.id()))
                .orElse(null);
        boolean isNewTarget = target == null;
        if (isNewTarget) {
            target = new ConnectionTarget();
            target.connection = connection;
            target.externalTargetId = Long.toString(installation.id());
        }
        target.displayName = installation.account().login();
        target.targetType = "Organization".equalsIgnoreCase(installation.targetType())
                ? ConnectionTargetType.ORGANIZATION : ConnectionTargetType.PERSONAL_ACCOUNT;
        target.status = ConnectionTargetStatus.ACTIVE;
        target.providerMetadata = connection.providerMetadata;
        if (isNewTarget) targetRepository.persist(target);
        connectionRepository.flush();
        targetRepository.flush();
        return new AuthorizationCallbackResponse(toResponse(connection), toResponse(target), returnPath);
    }

    private static ConnectionResponse toResponse(Connection connection) {
        return new ConnectionResponse(connection.id, connection.provider, connection.authMethod, connection.status,
                connection.externalIdentity, connection.credentialExpiry, connection.createdAt, connection.lastModifiedAt);
    }

    private static ConnectionTargetResponse toResponse(ConnectionTarget target) {
        return new ConnectionTargetResponse(target.id, target.connection.id, target.externalTargetId,
                target.targetType, target.displayName, target.status);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private record IssueLocator(String owner, String repository, long number) {}
}
