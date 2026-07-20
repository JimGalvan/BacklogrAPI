package com.backlogr.intelligence.providers;

import com.backlogr.intelligence.domain.AiModelProvider;
import com.backlogr.intelligence.domain.Prompt;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

public interface AiService {

    boolean supports(AiModelProvider provider);

    AiModelProvider getProvider();

    String getModelName();

    /** Waits for the full response before returning. */
    Uni<String> ask(Prompt prompt);

    /** Emits one token at a time as the model generates it. */
    Multi<String> stream(Prompt prompt);
}
