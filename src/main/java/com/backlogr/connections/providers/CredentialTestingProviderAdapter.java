package com.backlogr.connections.providers;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Connection;

public interface CredentialTestingProviderAdapter extends ProviderAdapter {
    Result<Void> test(Connection connection);
}
