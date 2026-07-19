package com.backlogr.accounts.core;

import com.backlogr.accounts.domain.User;
import com.backlogr.workspaces.domain.Workspace;
import com.backlogr.workspaces.domain.WorkspaceMember;
import com.backlogr.accounts.domain.dto.CreateUserRequest;
import com.backlogr.accounts.domain.dto.UserResponse;
import com.backlogr.accounts.domain.UserMapper;
import com.backlogr.accounts.repository.UserRepository;
import com.backlogr.workspaces.repository.WorkspaceMemberRepository;
import com.backlogr.workspaces.repository.WorkspaceRepository;
import com.backlogr.common.Result;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.mindrot.jbcrypt.BCrypt;

import java.util.UUID;

@ApplicationScoped
public class UserCore {

    @Inject
    UserRepository userRepository;

    @Inject
    UserMapper userMapper;

    @Inject
    WorkspaceRepository workspaceRepository;

    @Inject
    WorkspaceMemberRepository workspaceMemberRepository;

    @Transactional
    public Result<UserResponse> createUser(CreateUserRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            return Result.conflict("A user with that email already exists.");
        }

        User user = new User();
        user.email = request.email();
        user.passwordHash = BCrypt.hashpw(request.password(), BCrypt.gensalt());
        user.name = request.name();
        userRepository.persist(user);

        Workspace workspace = new Workspace();
        workspace.name = "My Workspace";
        workspace.ownerId = user.id;
        workspaceRepository.persist(workspace);

        WorkspaceMember member = new WorkspaceMember();
        member.workspaceId = workspace.id;
        member.userId = user.id;
        workspaceMemberRepository.persist(member);

        return Result.created(userMapper.toResponse(user));
    }

    public Result<UserResponse> getMe(UUID userId) {
        User user = userRepository.findById(userId);
        if (user == null) {
            return Result.notFound("User not found.");
        }
        return Result.ok(userMapper.toResponse(user));
    }
}
