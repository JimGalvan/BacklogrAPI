package com.backlogr.connections.providers;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.ConnectionTarget;
import com.backlogr.sources.domain.DiscoveredResource;
import java.util.List;

public interface ResourceDiscoveryProviderAdapter extends ProviderAdapter {
    Result<List<DiscoveredResource>> discoverResources(Connection connection, ConnectionTarget target);
}
