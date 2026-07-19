package com.backlogr.sources.domain;

import com.backlogr.sources.domain.dto.SourceRepositoryResponse;
import com.backlogr.sources.domain.SourceRepository;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface SourceRepositoryMapper {

    @Mapping(target = "addedAt", source = "createdAt")
    SourceRepositoryResponse toResponse(SourceRepository sourceRepository);

    List<SourceRepositoryResponse> toResponseList(List<SourceRepository> sourceRepositories);
}
