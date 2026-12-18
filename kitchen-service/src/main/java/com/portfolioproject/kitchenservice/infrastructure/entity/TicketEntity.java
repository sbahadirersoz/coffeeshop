package com.portfolioproject.kitchenservice.infrastructure.entity;


import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "kitchen_tickets")
public class TicketEntity {
    @Id
    private UUID id;
    private int tableNo;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ticket_lines", joinColumns = @JoinColumn(name = "ticket_id"))
    @OrderColumn(name = "line_no")
    private List<TicketLineEmbeddable> lines = new ArrayList<>();


    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketStatus status;
    @Version
    private Long version;

    public static TicketEntity fromAgg(TicketAggregate agg) {
        var embeddableList = new ArrayList<>(agg.getLines().stream().map(TicketLineEmbeddable::from).toList());

        return new TicketEntity(agg.getOrderId(), agg.getTableNo(), embeddableList, agg.getReceivedAt(), agg.getStatus());
    }

    public TicketAggregate toDomain() {
        List<TicketLineEmbeddable> embdLines = getLines();
        List<TicketLine> list = embdLines.stream().map(ticketLineEmbeddable -> ticketLineEmbeddable.toDomain()).toList();
        return TicketAggregate.reconstitute(id, getTableNo(), list, getReceivedAt(), getStatus());
    }

    public void updateStatus(TicketStatus status) {
        this.status = status;
    }


    protected TicketEntity() {
    }

    public int getTableNo() {
        return tableNo;
    }

    public List<TicketLineEmbeddable> getLines() {
        return Collections.unmodifiableList(lines);
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public TicketStatus getStatus() {
        return status;
    }

    private TicketEntity(UUID id, int tableNo, List<TicketLineEmbeddable> lines, Instant receivedAt, TicketStatus status) {
        this.id = id;
        this.tableNo = tableNo;
        this.lines = lines;
        this.receivedAt = receivedAt;
        this.status = status;
    }
}
