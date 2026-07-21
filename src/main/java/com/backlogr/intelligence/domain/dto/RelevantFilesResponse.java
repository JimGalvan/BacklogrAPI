package com.backlogr.intelligence.domain.dto;

import java.util.List;
import java.util.UUID;

/** Provider-neutral indexed excerpts relevant to one ticket. */
public record RelevantFilesResponse(
        Grounding grounding,
        boolean indexing,
        List<RelevantFile> files,
        List<String> warnings) {

    public RelevantFilesResponse {
        files = files == null ? List.of() : List.copyOf(files);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }

    public enum Grounding {
        TICKET,
        TICKET_AND_CODE
    }

    public record RelevantFile(
            UUID sourceId,
            String sourceName,
            String revision,
            String path,
            String webUrl,
            List<RelevantMatch> matches) {

        public RelevantFile {
            matches = matches == null ? List.of() : List.copyOf(matches);
        }
    }

    public record RelevantMatch(
            Integer startLine,
            Integer endLine,
            String excerpt,
            String webUrl) {
    }
}
