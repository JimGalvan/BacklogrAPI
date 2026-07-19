package com.backlogr.connections.providers;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Connection;
import com.backlogr.connections.domain.DiscoveredTarget;
import java.util.List;

public interface TargetDiscoveryProviderAdapter extends ProviderAdapter {
    Result<List<DiscoveredTarget>> discoverTargets(Connection connection);
}
