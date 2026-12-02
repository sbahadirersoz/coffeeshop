package com.portfolioproject.orderservice.domain.events;

import com.portfolioproject.commonshared.Events.IDomainEvent;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import org.springframework.core.annotation.Order;

public final class OrderPlacedEvent  implements IDomainEvent
{
    private OrderID orderID;

    private OrderPlacedEvent(OrderID orderID) {
        this.orderID = orderID;
    }


    public OrderID getOrderID() {
        return orderID;
    }

    public  static OrderPlacedEvent create(OrderID id)
    {
        return new OrderPlacedEvent(id);
    }
}
