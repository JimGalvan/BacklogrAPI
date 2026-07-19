package com.backlogr.sources.domain;

import com.backlogr.sources.domain.dto.SourceResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface SourceMapper {

    @Mapping(target = "addedAt", source = "createdAt")
    SourceResponse toResponse(Source source);

    List<SourceResponse> toResponseList(List<Source> sources);
}
