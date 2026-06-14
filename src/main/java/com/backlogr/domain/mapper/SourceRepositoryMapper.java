package com.backlogr.domain.mapper;

import com.backlogr.domain.dto.repository.SourceRepositoryResponse;
import com.backlogr.domain.entities.sourcerepository.SourceRepository;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface SourceRepositoryMapper {

    @Mapping(target = "addedAt", source = "createdAt")
    SourceRepositoryResponse toResponse(SourceRepository sourceRepository);

    List<SourceRepositoryResponse> toResponseList(List<SourceRepository> sourceRepositories);
}
