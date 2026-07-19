package com.backlogr.services.provider;

import com.backlogr.common.Result;
import com.backlogr.domain.entities.connection.Connection;
import com.backlogr.domain.entities.connection.ConnectionTarget;
import com.backlogr.domain.model.DiscoveredResource;
import java.util.List;

public interface ResourceDiscoveryProviderAdapter extends ProviderAdapter {
    Result<List<DiscoveredResource>> discoverResources(Connection connection, ConnectionTarget target);
}
