package com.backlogr.tickets.providers;

import com.backlogr.connections.domain.Provider;
import com.backlogr.common.Result;
import com.backlogr.connections.domain.AuthTokens;
import com.backlogr.tickets.domain.TicketComment;
import com.backlogr.tickets.domain.TicketData;

import java.util.List;

public interface ProviderService {

    boolean supports(Provider provider);

    Provider getProvider();

    Result<AuthTokens> refreshToken(String refreshToken);

    Result<TicketData> fetch(String key, String cloudId, String accessToken);

    Result<List<TicketComment>> fetchComments(String key, String cloudId, String accessToken);
}
