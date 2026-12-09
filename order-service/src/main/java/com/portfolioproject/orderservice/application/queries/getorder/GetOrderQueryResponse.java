package com.portfolioproject.orderservice.application.queries.getorder;

import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record GetOrderQueryResponse(UUID id, int tableNo, String waiterUsername, OrderStatus status,
                                    List<Line> lines, BigDecimal total) {

    public record Line(UUID menuItemId, String name, BigDecimal unitPrice, int quantity) {
    }

    public static GetOrderQueryResponse   fromAgg(OrderAggregate aggregate) {

        var lines = aggregate.getLines().stream().map(x -> new Line(x.menuItemID(), x.name(), x.unitPrice(), x.quantity())).toList();
        return new GetOrderQueryResponse
                (
                        aggregate.getId().getOrderID(),
                        aggregate.getTableNo(),
                        aggregate.getWaiterUsername(),
                        aggregate.getStatus(),
                        lines,
                        aggregate.total()

                );
    }
}
