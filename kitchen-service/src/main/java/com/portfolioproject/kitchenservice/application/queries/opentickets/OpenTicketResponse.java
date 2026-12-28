package com.portfolioproject.kitchenservice.application.queries.opentickets;

import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OpenTicketResponse(UUID orderId, int tableNo, TicketStatus status, List<TicketLine> lines,
                                 Instant receivedAt) {
    public static OpenTicketResponse fromAgg(TicketAggregate aggregate) {
        return new OpenTicketResponse(aggregate.getOrderId(), aggregate.getTableNo(), aggregate.getStatus(), aggregate.getLines(), aggregate.getReceivedAt());
    }
}
