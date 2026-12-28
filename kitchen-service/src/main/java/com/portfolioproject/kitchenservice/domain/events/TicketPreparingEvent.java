package com.portfolioproject.kitchenservice.domain.events;

import com.portfolioproject.commonshared.Events.IDomainEvent;

import java.util.UUID;

public class TicketPreparingEvent implements IDomainEvent
{
 private UUID orderId;

    public UUID getOrderId() {
        return orderId;
    }

    public TicketPreparingEvent(UUID orderId) {
        this.orderId = orderId;
    }
}
