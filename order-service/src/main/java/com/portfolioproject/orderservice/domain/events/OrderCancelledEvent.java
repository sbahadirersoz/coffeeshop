package com.portfolioproject.orderservice.domain.events;

import com.portfolioproject.commonshared.Events.IDomainEvent;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;

public final class OrderCancelledEvent implements IDomainEvent {
    private final OrderID orderID;


    public OrderID getOrderID() {
        return orderID;
    }

    private OrderCancelledEvent(OrderID orderID) {
        this.orderID = orderID;
    }

    public static OrderCancelledEvent create(OrderID id) {
        return new OrderCancelledEvent(id);
    }
}
