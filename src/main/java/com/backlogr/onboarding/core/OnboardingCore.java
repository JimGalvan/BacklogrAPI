package com.backlogr.onboarding.core;

import com.backlogr.common.Result;
import com.backlogr.onboarding.domain.OnboardingResponse;
import com.backlogr.onboarding.domain.OnboardingStep;
import com.backlogr.accounts.domain.User;
import com.backlogr.workspaces.domain.Workspace;
import com.backlogr.workspaces.domain.WorkspaceMapper;
import com.backlogr.accounts.repository.UserRepository;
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
        OnboardingStep step = completed ? OnboardingStep.DONE : OnboardingStep.CONNECT;
        return Result.ok(new OnboardingResponse(
                completed,
                step,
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
