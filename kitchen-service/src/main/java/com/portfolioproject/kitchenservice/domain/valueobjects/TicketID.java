package com.portfolioproject.kitchenservice.domain.valueobjects;

import com.portfolioproject.commonshared.Abstracts.AggregateID;

import java.util.UUID;

public class TicketID extends AggregateID
{
    private UUID value ;
    private TicketID(UUID value) {
        this.value = value;
    }

    public static TicketID createFromUUID(UUID id) {
        return new TicketID(id);
    }

    public static TicketID create() {
        return new TicketID(UUID.randomUUID());
    }
    public UUID getTicketID() {
        return value;
    }


}
