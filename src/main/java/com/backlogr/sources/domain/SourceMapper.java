package com.backlogr.sources.domain;

import com.backlogr.sources.domain.dto.SourceResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface SourceMapper {

    @Mapping(target = "addedAt", source = "createdAt")
    @Mapping(target = "failure", expression = "java(toIndexFailure(source))")
    SourceResponse toResponse(Source source);

    List<SourceResponse> toResponseList(List<Source> sources);

    default com.backlogr.intelligence.code.CodeIntelligenceContracts.IndexFailure toIndexFailure(
            Source source) {
        if (source.indexFailureCode == null
                || source.indexFailureStage == null
                || source.indexFailureMessage == null) {
            return null;
        }
        return new com.backlogr.intelligence.code.CodeIntelligenceContracts.IndexFailure(
                source.indexFailureCode,
                source.indexFailureStage,
                source.indexFailureMessage,
                Boolean.TRUE.equals(source.indexFailureCanRetry));
    }
}
