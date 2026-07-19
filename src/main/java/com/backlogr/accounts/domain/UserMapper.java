package com.backlogr.accounts.domain;

import com.backlogr.accounts.domain.User;
import com.backlogr.accounts.domain.dto.UserResponse;
import org.mapstruct.Mapper;

@Mapper
public interface UserMapper {

    UserResponse toResponse(User user);
}
