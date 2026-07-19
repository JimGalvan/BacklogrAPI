package com.backlogr.connections.domain;

/**
 * What a {@link Provider} can be used for. A provider may support more than one
 * capability (e.g. Azure DevOps offers both work-item tracking and source control).
 */
public enum ProviderCapability {
    WORK_ITEM_TRACKING,
    SOURCE_CONTROL
}
