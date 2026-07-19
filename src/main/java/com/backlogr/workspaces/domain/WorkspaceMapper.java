package com.backlogr.workspaces.domain;

import com.backlogr.workspaces.domain.Workspace;
import com.backlogr.workspaces.domain.WorkspaceMember;
import com.backlogr.workspaces.domain.dto.WorkspaceMemberResponse;
import com.backlogr.workspaces.domain.dto.WorkspaceResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface WorkspaceMapper {

    WorkspaceResponse toResponse(Workspace workspace);

    List<WorkspaceResponse> toResponseList(List<Workspace> workspaces);

    @Mapping(target = "email",    source = "user.email")
    @Mapping(target = "name",     source = "user.name")
    @Mapping(target = "joinedAt", source = "createdAt")
    WorkspaceMemberResponse toMemberResponse(WorkspaceMember member);

    List<WorkspaceMemberResponse> toMemberResponseList(List<WorkspaceMember> members);
}
