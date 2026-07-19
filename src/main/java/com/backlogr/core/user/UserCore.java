package com.backlogr.core.user;

import com.backlogr.domain.entities.user.User;
import com.backlogr.domain.entities.workspace.Workspace;
import com.backlogr.domain.entities.workspace.WorkspaceMember;
import com.backlogr.domain.dto.user.CreateUserRequest;
import com.backlogr.domain.dto.user.UserResponse;
import com.backlogr.domain.mapper.UserMapper;
import com.backlogr.repository.user.UserRepository;
import com.backlogr.repository.workspace.WorkspaceMemberRepository;
import com.backlogr.repository.workspace.WorkspaceRepository;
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
