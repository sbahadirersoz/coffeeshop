package com.portfolioproject.orderservice.infrastructure.entity;

import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.util.UUID;

// one row of order_lines; order_id and line_no come from OrderEntity's @CollectionTable and @OrderColumn
@Embeddable
public class OrderLineEmbeddable
{
    @Column(nullable = false)
    private UUID menuItemId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false)
    private int quantity;

    protected OrderLineEmbeddable() {
    }

    private OrderLineEmbeddable(UUID menuItemId, String name, BigDecimal unitPrice, int quantity) {
        this.menuItemId = menuItemId;
        this.name = name;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    public static OrderLineEmbeddable from(OrderLine line) {
        return new OrderLineEmbeddable(line.menuItemID(), line.name(), line.unitPrice(), line.quantity());
    }

    // rows were validated when the order was placed, so the record is built directly
    public OrderLine toDomain() {
        return new OrderLine(menuItemId, name, unitPrice, quantity);
    }
}
