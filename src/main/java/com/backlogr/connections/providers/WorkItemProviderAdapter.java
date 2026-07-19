package com.backlogr.connections.providers;

import com.backlogr.common.Result;
import com.backlogr.connections.domain.Connection;
import com.backlogr.tickets.domain.TicketComment;
import com.backlogr.tickets.domain.TicketData;
import java.util.List;

public interface WorkItemProviderAdapter extends ProviderAdapter {
    Result<TicketData> fetchWorkItem(Connection connection, String externalId);
    Result<List<TicketComment>> fetchComments(Connection connection, String externalId);
}
