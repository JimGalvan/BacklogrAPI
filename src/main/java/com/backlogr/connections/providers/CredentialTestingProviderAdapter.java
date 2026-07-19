package com.backlogr.connections.providers;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.dto.ConnectionTestResponse;

/**
 * Provider-specific credential check. Implementations may update the connection's and its
 * targets' statuses to reflect what the provider reported; the core runs them transactionally.
 */
public interface CredentialTestingProviderAdapter extends ProviderAdapter {

    Result<ConnectionTestResponse> test(Connection connection);
}
