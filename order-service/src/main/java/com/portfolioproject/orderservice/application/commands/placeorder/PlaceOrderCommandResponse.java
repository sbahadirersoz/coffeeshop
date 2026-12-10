package com.portfolioproject.orderservice.application.commands.placeorder;

import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record PlaceOrderCommandResponse(UUID id, OrderStatus status, BigDecimal total)
{
    public  static PlaceOrderCommandResponse fromAgg(OrderAggregate aggregate)
    {
        return new PlaceOrderCommandResponse
                (
                aggregate.getId().getOrderID(),
                aggregate.getStatus(),
                aggregate.total()
                );
    }
}
