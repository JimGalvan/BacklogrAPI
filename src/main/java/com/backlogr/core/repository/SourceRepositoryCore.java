package com.backlogr.core.repository;

import com.backlogr.common.Result;
import com.backlogr.core.BaseCore;
import com.backlogr.core.provider.ProviderCore;
import com.backlogr.domain.dto.repository.AddSourceRepositoryRequest;
import com.backlogr.domain.dto.repository.SourceRepositoryResponse;
import com.backlogr.domain.mapper.SourceRepositoryMapper;
import com.backlogr.domain.entities.sourcerepository.SourceRepository;
import com.backlogr.domain.entities.connection.Connection;
import com.backlogr.domain.enums.Provider;
import com.backlogr.domain.enums.RepositoryStatus;
import com.backlogr.domain.model.SourceRepositoryMetadata;
import com.backlogr.domain.model.SourceRepositoryPath;
import com.backlogr.repository.sourcerepository.SourceRepositoryRepository;
import com.backlogr.repository.connection.ConnectionRepository;
import com.backlogr.services.sourcerepository.SourceRepositoryProviderResolver;
import com.backlogr.services.sourcerepository.SourceRepositoryProviderService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.WebApplicationException;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class SourceRepositoryCore extends BaseCore {

    @Inject
    SourceRepositoryProviderResolver sourceRepositoryProviderResolver;

    @Inject
    ConnectionRepository connectionRepository;

    @Inject
    ProviderCore providerCore;

    @Inject
    SourceRepositoryRepository sourceRepositoryRepository;

    @Inject
    SourceRepositoryMapper sourceRepositoryMapper;

    @Transactional
    public Result<SourceRepositoryResponse> addSourceRepository(UUID userId, UUID workspaceId, AddSourceRepositoryRequest request) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }

        URI sourceRepositoryUrl;
        try {
            sourceRepositoryUrl = URI.create(request.repositoryUrl().trim());
        } catch (IllegalArgumentException exception) {
            return Result.badRequest("Invalid repository URL.");
        }

        SourceRepositoryProviderService sourceRepositoryProvider = sourceRepositoryProviderResolver.findByHostUrl(sourceRepositoryUrl).orElse(null);
        if (sourceRepositoryProvider == null) {
            // TODO: This has hardcoded supported providers, update it to use dynamic
            return Result.badRequest("Unsupported repository host.");
        }

        Provider provider = sourceRepositoryProvider.getProvider();
        Result<Void> availability = providerCore.requireAvailable(provider);
        if (!availability.isSuccess()) return availability.asError();
        Connection integration = connectionRepository
                .findByUserIdAndProvider(userId, provider)
                .orElse(null);

        if (integration == null) {
            return Result.badRequest("Connect " + provider + " first.");
        }

        SourceRepositoryPath repositoryPath;
        try {
            repositoryPath = sourceRepositoryProvider.getSourceRepositoryPath(sourceRepositoryUrl);
        } catch (IllegalArgumentException exception) {
            return Result.badRequest(exception.getMessage());
        }

        SourceRepositoryMetadata repositoryMetadata;
        try {
            repositoryMetadata = sourceRepositoryProvider.fetchMetadata(repositoryPath, integration.accessCredential);
        } catch (WebApplicationException exception) {
            int status = exception.getResponse().getStatus();
            if (status == 401 || status == 403) {
                return Result.badRequest(provider + " rejected the personal access token. Check the token and its scopes.");
            }
            if (status == 404) {
                return Result.notFound("Repository not found on " + provider + ".");
            }
            return Result.internalError("Failed to fetch repository from " + provider + ": " + exception.getMessage());
        } catch (Exception exception) {
            return Result.internalError("Failed to fetch repository from " + provider + ": " + exception.getMessage());
        }

        if (sourceRepositoryRepository.existsByWorkspaceIdAndProviderAndExternalRepositoryId(workspaceId, provider, repositoryMetadata.externalRepositoryId())) {
            return Result.conflict("This repository is already added to the workspace.");
        }

        SourceRepository sourceRepository = new SourceRepository();
        sourceRepository.workspaceId = workspaceId;
        sourceRepository.addedBy = userId;
        sourceRepository.provider = provider;
        sourceRepository.externalRepositoryId = repositoryMetadata.externalRepositoryId();
        sourceRepository.name = repositoryMetadata.name();
        sourceRepository.organization = repositoryPath.organization();
        sourceRepository.projectReference = repositoryPath.projectReference();
        sourceRepository.defaultBranch = repositoryMetadata.defaultBranch();
        sourceRepository.remoteUrl = repositoryMetadata.remoteUrl();
        sourceRepository.webUrl = repositoryMetadata.webUrl();
        sourceRepository.status = RepositoryStatus.CONNECTED;

        sourceRepositoryRepository.persist(sourceRepository);
        sourceRepositoryRepository.flush();
        return Result.created(sourceRepositoryMapper.toResponse(sourceRepository));
    }

    public Result<List<SourceRepositoryResponse>> listRepositories(UUID userId, UUID workspaceId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        List<SourceRepositoryResponse> repositories =
                sourceRepositoryMapper.toResponseList(sourceRepositoryRepository.findByWorkspaceId(workspaceId));
        return Result.ok(repositories);
    }

    public Result<SourceRepositoryResponse> getRepository(UUID userId, UUID workspaceId, UUID repositoryId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        return sourceRepositoryRepository.findByIdAndWorkspaceId(repositoryId, workspaceId)
                .map(sourceRepositoryMapper::toResponse)
                .map(Result::ok)
                .orElseGet(() -> Result.notFound("Repository not found."));
    }

    @Transactional
    public Result<Void> removeRepository(UUID userId, UUID workspaceId, UUID repositoryId) {
        Result<Void> membership = requireWorkspaceMember(userId, workspaceId);
        if (!membership.isSuccess()) {
            return membership.asError();
        }
        SourceRepository sourceRepository = sourceRepositoryRepository.findByIdAndWorkspaceId(repositoryId, workspaceId).orElse(null);
        if (sourceRepository == null) {
            return Result.notFound("Repository not found.");
        }
        sourceRepositoryRepository.delete(sourceRepository);
        return Result.ok(null);
    }
}
