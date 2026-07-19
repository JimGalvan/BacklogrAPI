package com.backlogr.services.provider;

import com.backlogr.common.Result;
import com.backlogr.domain.entities.connection.Connection;
import com.backlogr.domain.model.DiscoveredTarget;
import java.util.List;

public interface TargetDiscoveryProviderAdapter extends ProviderAdapter {
    Result<List<DiscoveredTarget>> discoverTargets(Connection connection);
}
