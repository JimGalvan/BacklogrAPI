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

import java.net.URI;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class SourceCore extends BaseCore {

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
        return Result.created(sourceMapper.toResponse(source));
    }

    public Result<List<SourceResponse>> listSources(UUID userId, UUID workspaceId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        List<SourceResponse> sources =
                sourceMapper.toResponseList(sourceRepository.findByWorkspaceId(workspaceId));
        return Result.ok(sources);
    }

    public Result<SourceResponse> getSource(UUID userId, UUID workspaceId, UUID sourceId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        return sourceRepository.findByIdAndWorkspaceId(sourceId, workspaceId)
                .map(sourceMapper::toResponse)
                .map(Result::ok)
                .orElseGet(() -> Result.notFound("Source not found."));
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
}
