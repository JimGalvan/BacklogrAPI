package com.backlogr.services.provider;

import com.backlogr.common.Result;
import com.backlogr.domain.entities.connection.Connection;

public interface CredentialTestingProviderAdapter extends ProviderAdapter {
    Result<Void> test(Connection connection);
}
