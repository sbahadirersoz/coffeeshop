package com.portfolioproject.kitchenservice.domain.events;

import com.portfolioproject.commonshared.Events.IDomainEvent;

import java.util.UUID;

public  final class TicketReadyEvent implements IDomainEvent
{
    private UUID orderID;

    public TicketReadyEvent(UUID orderID) {
        this.orderID = orderID;
    }

    public UUID getOrderId() {
        return orderID;
    }
}
