package com.backlogr.connections.providers;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.ConnectionTarget;

public interface RepositoryAccessProviderAdapter extends ProviderAdapter {
    Result<String> readFile(Connection connection, ConnectionTarget target, String repositoryId, String path, String revision);
}
