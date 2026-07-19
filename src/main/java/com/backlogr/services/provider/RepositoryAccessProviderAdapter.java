package com.backlogr.services.provider;

import com.backlogr.common.Result;
import com.backlogr.domain.entities.connection.Connection;
import com.backlogr.domain.entities.connection.ConnectionTarget;

public interface RepositoryAccessProviderAdapter extends ProviderAdapter {
    Result<String> readFile(Connection connection, ConnectionTarget target, String repositoryId, String path, String revision);
}
