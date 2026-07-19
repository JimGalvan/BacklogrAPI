package com.backlogr.services.provider;

import com.backlogr.common.Result;
import com.backlogr.domain.entities.connection.Connection;
import com.backlogr.domain.model.TicketComment;
import com.backlogr.domain.model.TicketData;
import java.util.List;

public interface WorkItemProviderAdapter extends ProviderAdapter {
    Result<TicketData> fetchWorkItem(Connection connection, String externalId);
    Result<List<TicketComment>> fetchComments(Connection connection, String externalId);
}
