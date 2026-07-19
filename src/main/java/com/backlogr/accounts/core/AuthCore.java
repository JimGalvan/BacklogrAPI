package com.backlogr.accounts.core;

import com.backlogr.accounts.core.UserCore;
import com.backlogr.accounts.domain.dto.RegistrationResponse;
import com.backlogr.accounts.domain.dto.CreateUserRequest;
import com.backlogr.accounts.domain.dto.UserResponse;
import com.backlogr.accounts.domain.User;
import com.backlogr.accounts.domain.dto.LoginRequest;
import com.backlogr.accounts.domain.dto.LoginResponse;
import com.backlogr.accounts.domain.dto.RefreshRequest;
import com.backlogr.workspaces.domain.Workspace;
import com.backlogr.workspaces.domain.WorkspaceMapper;
import com.backlogr.accounts.repository.UserRepository;
import com.backlogr.workspaces.repository.WorkspaceRepository;
import com.backlogr.common.Result;
import io.smallrye.jwt.build.Jwt;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.mindrot.jbcrypt.BCrypt;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@ApplicationScoped
public class AuthCore {

    private static final Duration JWT_TTL           = Duration.ofHours(1);
    private static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(30);

    @Inject
    UserRepository userRepository;

    @Inject
    UserCore userCore;

    @Inject
    WorkspaceRepository workspaceRepository;

    @Inject
    WorkspaceMapper workspaceMapper;

    @Transactional
    public Result<RegistrationResponse> register(CreateUserRequest request) {
        Result<UserResponse> createdUser = userCore.createUser(request);
        if (!createdUser.isSuccess()) {
            return createdUser.asError();
        }

        User user = userRepository.findByEmail(request.email()).orElseThrow();
        Workspace workspace = workspaceRepository.findFirstByOwnerId(user.id).orElseThrow();
        LoginResponse tokens = issueTokens(user);

        return Result.created(new RegistrationResponse(
                createdUser.getValue(),
                tokens.token(),
                tokens.refreshToken(),
                workspaceMapper.toResponse(workspace)
        ));
    }

    @Transactional
    public Result<LoginResponse> login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email()).orElse(null);

        if (user == null || !BCrypt.checkpw(request.password(), user.passwordHash)) {
            return Result.unauthorized("Invalid email or password.");
        }

        return Result.ok(issueTokens(user));
    }

    @Transactional
    public Result<LoginResponse> refresh(RefreshRequest request) {
        User user = userRepository.findByRefreshToken(request.refreshToken()).orElse(null);

        if (user == null || user.refreshTokenExpiry == null || Instant.now().isAfter(user.refreshTokenExpiry)) {
            return Result.unauthorized("Invalid or expired refresh token.");
        }

        return Result.ok(issueTokens(user));
    }

    @Transactional
    public Result<Void> logout(UUID userId) {
        User user = userRepository.findById(userId);
        if (user == null) {
            return Result.notFound("User not found.");
        }
        user.refreshToken = null;
        user.refreshTokenExpiry = null;
        return Result.ok(null);
    }

    private LoginResponse issueTokens(User user) {
        String jwt = Jwt.issuer("backlogr")
                .subject(user.id.toString())
                .claim("email", user.email)
                .expiresIn(JWT_TTL)
                .sign();

        user.refreshToken = UUID.randomUUID().toString();
        user.refreshTokenExpiry = Instant.now().plus(REFRESH_TOKEN_TTL);

        return new LoginResponse(jwt, user.refreshToken);
    }
}
