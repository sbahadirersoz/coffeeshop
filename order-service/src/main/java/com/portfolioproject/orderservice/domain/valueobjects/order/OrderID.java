package com.portfolioproject.orderservice.domain.valueobjects.order;

import com.portfolioproject.commonshared.Abstracts.AggregateID;

import java.util.UUID;

public class OrderID  extends AggregateID
{
    private UUID value ;
    private OrderID(UUID value) {
        this.value = value;
    }

    public static OrderID createFromUUID(UUID id) {
        return new OrderID(id);
    }

    public static OrderID create() {
        return new OrderID(UUID.randomUUID());
    }
    public UUID getOrderID() {
        return value;
    }


}
