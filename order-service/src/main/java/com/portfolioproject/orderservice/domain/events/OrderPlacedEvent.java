package com.portfolioproject.orderservice.domain.events;

import com.portfolioproject.commonshared.Events.IDomainEvent;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;

import java.util.List;

public final class OrderPlacedEvent implements IDomainEvent {
    private final OrderID orderID;
    private final int tableNo;
    private final List<OrderLine> lines;

    private OrderPlacedEvent(OrderID orderID, int tableNo, List<OrderLine> lines) {
        this.orderID = orderID;
        this.tableNo = tableNo;
        this.lines = lines;
    }

    public int getTableNo() {
        return tableNo;
    }

    public List<OrderLine> getLines() {
        return lines;
    }

    public OrderID getOrderID() {
        return orderID;
    }

    public static OrderPlacedEvent create(OrderID id, int tableNo, List<OrderLine> lines) {
        return new OrderPlacedEvent(id, tableNo, lines);
    }
}
