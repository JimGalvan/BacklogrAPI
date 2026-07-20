package com.backlogr.sources.core;

import com.backlogr.common.Result;
import com.backlogr.workspaces.core.BaseCore;
import com.backlogr.connections.core.ProviderCore;
import com.backlogr.sources.domain.dto.AddSourceRequest;
import com.backlogr.sources.domain.dto.SourceResponse;
import com.backlogr.sources.domain.SourceMapper;
import com.backlogr.sources.domain.Source;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.Provider;
import com.backlogr.connections.domain.ProviderResourceType;
import com.backlogr.intelligence.code.CodeIntelligenceContracts;
import com.backlogr.intelligence.code.CodeIntelligenceFailureConstants;
import com.backlogr.intelligence.code.CodeIntelligenceGateway;
import com.backlogr.sources.domain.SourceAccessCredential;
import com.backlogr.sources.domain.SourceStatus;
import com.backlogr.sources.domain.SourceMetadata;
import com.backlogr.sources.domain.SourceLocator;
import com.backlogr.sources.repository.SourceRepository;
import com.backlogr.connections.repository.ConnectionRepository;
import com.backlogr.sources.providers.SourceProviderResolver;
import com.backlogr.sources.providers.SourceProviderService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.WebApplicationException;
import org.jboss.logging.Logger;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class SourceCore extends BaseCore {

    private static final Logger LOG = Logger.getLogger(SourceCore.class);

    @Inject
    SourceProviderResolver sourceProviderResolver;

    @Inject
    ConnectionRepository connectionRepository;

    @Inject
    ProviderCore providerCore;

    @Inject
    SourceRepository sourceRepository;

    @Inject
    SourceMapper sourceMapper;

    @Inject
    CodeIntelligenceGateway codeIntelligenceGateway;

    @Transactional
    public Result<SourceResponse> addSource(UUID userId, UUID workspaceId, AddSourceRequest request) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }

        URI sourceUrl;
        try {
            sourceUrl = URI.create(request.url().trim());
        } catch (IllegalArgumentException exception) {
            return Result.badRequest("Invalid source URL.");
        }

        SourceProviderService sourceProvider = sourceProviderResolver.findByHostUrl(sourceUrl).orElse(null);
        if (sourceProvider == null) {
            // TODO: This has hardcoded supported providers, update it to use dynamic
            return Result.badRequest("Unsupported source host.");
        }

        Provider provider = sourceProvider.getProvider();
        Result<Void> availability = providerCore.requireAvailable(provider);
        if (!availability.isSuccess()) return availability.asError();
        Connection connection = connectionRepository
                .findByUserIdAndProvider(userId, provider)
                .orElse(null);

        if (connection == null) {
            return Result.badRequest("Connect " + provider + " first.");
        }

        SourceLocator sourceLocator;
        try {
            sourceLocator = sourceProvider.getSourceLocator(sourceUrl);
        } catch (IllegalArgumentException exception) {
            return Result.badRequest(exception.getMessage());
        }

        SourceMetadata sourceMetadata;
        try {
            sourceMetadata = sourceProvider.fetchMetadata(sourceLocator, connection);
        } catch (WebApplicationException exception) {
            int status = exception.getResponse().getStatus();
            if (status == 401 || status == 403) {
                return Result.badRequest(provider + " rejected the connection's credentials. Reconnect " + provider + " and try again.");
            }
            if (status == 404) {
                return Result.notFound("Source not found on " + provider + ".");
            }
            return Result.internalError("Failed to fetch source from " + provider + ": " + exception.getMessage());
        } catch (Exception exception) {
            return Result.internalError("Failed to fetch source from " + provider + ": " + exception.getMessage());
        }

        if (sourceRepository.existsByWorkspaceIdAndProviderAndExternalSourceId(workspaceId, provider, sourceMetadata.externalSourceId())) {
            return Result.conflict("This source is already added to the workspace.");
        }

        Source source = new Source();
        source.workspaceId = workspaceId;
        source.addedBy = userId;
        source.provider = provider;
        source.sourceType = sourceProvider.getSourceType();
        source.externalSourceId = sourceMetadata.externalSourceId();
        source.name = sourceMetadata.name();
        source.organization = sourceLocator.organization();
        source.projectReference = sourceLocator.projectReference();
        source.defaultBranch = sourceMetadata.defaultBranch();
        source.remoteUrl = sourceMetadata.remoteUrl();
        source.webUrl = sourceMetadata.webUrl();
        source.status = SourceStatus.CONNECTED;

        sourceRepository.persist(source);
        sourceRepository.flush();
        if (source.sourceType == ProviderResourceType.REPOSITORY) {
            queueIndex(source, connection, sourceProvider);
        }
        return Result.created(sourceMapper.toResponse(source));
    }

    @Transactional
    public Result<List<SourceResponse>> listSources(UUID userId, UUID workspaceId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        List<Source> storedSources = sourceRepository.findByWorkspaceId(workspaceId);
        storedSources.forEach(this::refreshIndexStatus);
        List<SourceResponse> sources = sourceMapper.toResponseList(storedSources);
        return Result.ok(sources);
    }

    @Transactional
    public Result<SourceResponse> getSource(UUID userId, UUID workspaceId, UUID sourceId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        return sourceRepository.findByIdAndWorkspaceId(sourceId, workspaceId)
                .map(source -> {
                    refreshIndexStatus(source);
                    return sourceMapper.toResponse(source);
                })
                .map(Result::ok)
                .orElseGet(() -> Result.notFound("Source not found."));
    }

    @Transactional
    public Result<SourceResponse> reindexSource(UUID userId, UUID workspaceId, UUID sourceId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        Source source = sourceRepository.findByIdAndWorkspaceId(sourceId, workspaceId).orElse(null);
        if (source == null) {
            return Result.notFound("Source not found.");
        }
        if (source.sourceType != ProviderResourceType.REPOSITORY) {
            return Result.badRequest("This source type does not support repository indexing.");
        }
        UUID connectionOwner = source.addedBy != null ? source.addedBy : userId;
        Connection connection = connectionRepository
                .findByUserIdAndProvider(connectionOwner, source.provider)
                .orElse(null);
        if (connection == null) {
            return Result.badRequest("Reconnect " + source.provider + " before indexing this source.");
        }
        SourceProviderService sourceProvider = sourceProviderResolver
                .findByProvider(source.provider)
                .orElse(null);
        if (sourceProvider == null) {
            return Result.badRequest("The source provider is not available.");
        }
        queueIndex(source, connection, sourceProvider);
        return Result.ok(sourceMapper.toResponse(source));
    }

    @Transactional
    public Result<Void> removeSource(UUID userId, UUID workspaceId, UUID sourceId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        Source source = sourceRepository.findByIdAndWorkspaceId(sourceId, workspaceId).orElse(null);
        if (source == null) {
            return Result.notFound("Source not found.");
        }
        sourceRepository.delete(source);
        return Result.ok(null);
    }

    private void queueIndex(Source source, Connection connection, SourceProviderService sourceProvider) {
        markProfiling(source);
        SourceAccessCredential credential = null;
        try {
            credential = sourceProvider.resolveAccessCredential(connection);
            applyIndexResponse(source, codeIntelligenceGateway.index(toIndexRequest(source, credential)));
        } catch (Exception exception) {
            source.status = SourceStatus.FAILED;
            setFailure(
                    source,
                    CodeIntelligenceFailureConstants.Code.INDEXING_FAILED,
                    CodeIntelligenceFailureConstants.Stage.QUEUING_INDEX,
                    safeFailureReason(exception, credential),
                    true);
            LOG.warnf(
                    "Could not queue code indexing for workspace=%s source=%s provider=%s job=%s: %s",
                    source.workspaceId,
                    source.id,
                    source.provider,
                    source.indexJobId,
                    safeFailureReason(exception, credential));
        }
    }

    private void refreshIndexStatus(Source source) {
        if (source.status != SourceStatus.PROFILING || source.indexJobId == null) {
            return;
        }
        try {
            applyIndexResponse(source, codeIntelligenceGateway.getIndexStatus(source.indexJobId));
        } catch (Exception exception) {
            LOG.debugf(
                    "Could not refresh code-index status for workspace=%s source=%s job=%s: %s",
                    source.workspaceId,
                    source.id,
                    source.indexJobId,
                    safeFailureReason(exception, null));
        }
    }

    /**
     * Index lifecycle: CONNECTED → PROFILING → PROFILED | FAILED.
     * {@link #markProfiling} starts a cycle; this method settles it from a
     * code-intelligence response (or keeps PROFILING while the job is running).
     */
    private static void applyIndexResponse(
            Source source, CodeIntelligenceContracts.IndexResponse response) {
        if (response.jobId() != null) {
            source.indexJobId = response.jobId();
        }
        switch (response.status()) {
            case READY -> {
                source.status = SourceStatus.PROFILED;
                source.indexedRevision = response.revision();
                clearFailure(source);
            }
            case FAILED -> {
                source.status = SourceStatus.FAILED;
                CodeIntelligenceContracts.IndexFailure failure = response.failure();
                if (failure == null) {
                    setFailure(
                            source,
                            CodeIntelligenceFailureConstants.Code.INDEXING_FAILED,
                            CodeIntelligenceFailureConstants.Stage.MARKING_READY,
                            "Code intelligence reported a failed job without failure details.",
                            true);
                } else {
                    setFailure(source, failure.code(), failure.stage(), failure.message(), failure.canRetry());
                }
                LOG.warnf(
                        "Code indexing failed for workspace=%s source=%s job=%s code=%s stage=%s canRetry=%s: %s",
                        source.workspaceId,
                        source.id,
                        source.indexJobId,
                        source.indexFailureCode,
                        source.indexFailureStage,
                        source.indexFailureCanRetry,
                        source.indexFailureMessage);
            }
            default -> {
                source.status = SourceStatus.PROFILING;
                clearFailure(source);
            }
        }
    }

    /** Begins a new index cycle: fresh job id, no indexed revision yet. */
    private static void markProfiling(Source source) {
        source.status = SourceStatus.PROFILING;
        source.indexJobId = UUID.randomUUID();
        source.indexedRevision = null;
        clearFailure(source);
    }

    private static void setFailure(
            Source source,
            CodeIntelligenceFailureConstants.Code code,
            CodeIntelligenceFailureConstants.Stage stage,
            String message,
            boolean canRetry) {
        source.indexFailureCode = code;
        source.indexFailureStage = stage;
        String safeMessage = message == null || message.isBlank()
                ? "Code indexing failed."
                : message;
        source.indexFailureMessage = safeMessage.substring(
                0, Math.min(safeMessage.length(), CodeIntelligenceFailureConstants.MESSAGE_MAX_LENGTH));
        source.indexFailureCanRetry = canRetry;
    }

    private static void clearFailure(Source source) {
        source.indexFailureCode = null;
        source.indexFailureStage = null;
        source.indexFailureMessage = null;
        source.indexFailureCanRetry = null;
    }

    private static CodeIntelligenceContracts.IndexRequest toIndexRequest(
            Source source, SourceAccessCredential credential) {
        return new CodeIntelligenceContracts.IndexRequest(
                source.indexJobId,
                source.workspaceId,
                source.id,
                source.provider.name(),
                source.sourceType.name(),
                new CodeIntelligenceContracts.SourceLocator(
                        source.externalSourceId,
                        source.organization,
                        source.projectReference,
                        source.name,
                        source.defaultBranch),
                source.defaultBranch,
                new CodeIntelligenceContracts.Credential(
                        credential.scheme(), credential.value(), credential.expiresAt()));
    }

    private static String safeFailureReason(
            Exception exception, SourceAccessCredential credential) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }
        if (credential != null && credential.value() != null && !credential.value().isBlank()) {
            message = message.replace(credential.value(), "[redacted]");
        }
        return exception.getClass().getSimpleName() + ": " + message;
    }
}
