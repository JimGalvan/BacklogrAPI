package com.backlogr.core.onboarding;

import com.backlogr.common.Result;
import com.backlogr.domain.dto.onboarding.OnboardingResponse;
import com.backlogr.domain.dto.onboarding.OnboardingStep;
import com.backlogr.domain.entities.user.User;
import com.backlogr.domain.entities.workspace.Workspace;
import com.backlogr.domain.mapper.WorkspaceMapper;
import com.backlogr.repository.user.UserRepository;
import com.backlogr.repository.workspace.WorkspaceMemberRepository;
import com.backlogr.repository.workspace.WorkspaceRepository;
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

    public Result<OnboardingResponse> getStatus(UUID userId) {
        User user = userRepository.findById(userId);
        if (user == null) {
            return Result.notFound("User not found.");
        }

        Workspace workspace = findDefaultWorkspace(userId);
        if (workspace == null) {
            return Result.notFound("Default workspace not found.");
        }

        boolean completed = user.onboardingCompletedAt != null;
        return Result.ok(new OnboardingResponse(
                completed,
                completed ? OnboardingStep.DONE : OnboardingStep.CONNECT,
                workspaceMapper.toResponse(workspace),
                null,
                null,
                null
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
}
