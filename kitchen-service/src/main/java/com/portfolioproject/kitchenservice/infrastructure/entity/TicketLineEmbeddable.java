package com.portfolioproject.kitchenservice.infrastructure.entity;

import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class TicketLineEmbeddable {

    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private int quantity;

    protected TicketLineEmbeddable() {
    }

    private TicketLineEmbeddable(String name, int quantity) {
        this.name = name;
        this.quantity = quantity;
    }

    public static TicketLineEmbeddable from(TicketLine line) {
        return new TicketLineEmbeddable(line.name(), line.quantity());
    }

    // rows were validated when the order was placed, so the record is built directly
    public TicketLine toDomain() {
        return new TicketLine(name, quantity);
    }
}
