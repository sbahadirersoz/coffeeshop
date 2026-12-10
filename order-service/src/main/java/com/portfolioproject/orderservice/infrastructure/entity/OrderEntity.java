package com.portfolioproject.orderservice.infrastructure.entity;

import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class OrderEntity
{

    @Id
    private UUID id;

    @Column(nullable = false)
    private int tableNo;

    @Column(nullable = false)
    private String waiterUsername;

    @Column(nullable = false)
    private UUID waiterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    // lines are read with the order every time, so EAGER avoids LazyInitializationException in the mapper
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_lines", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    private List<OrderLineEmbeddable> lines = new ArrayList<>();

    @Version
    private Long version;

    protected OrderEntity() {
    }

    private OrderEntity(UUID id, int tableNo, String waiterUsername, UUID waiterId, OrderStatus status, List<OrderLineEmbeddable> lines) {
        this.id = id;
        this.tableNo = tableNo;
        this.waiterUsername = waiterUsername;
        this.waiterId = waiterId;
        this.status = status;
        this.lines = lines;
    }

    public static OrderEntity fromAggregate(OrderAggregate aggregate)
    {
        return new OrderEntity(
                aggregate.getId().getOrderID(),
                aggregate.getTableNo(),
                aggregate.getWaiterUsername(),
                aggregate.getWaiterId(),
                aggregate.getStatus(),
                new ArrayList<>(aggregate.getLines().stream().map(OrderLineEmbeddable::from).toList())
        );
    }

    // only status changes after an order is placed; update the loaded entity so its version is kept
    public void updateStatus(OrderStatus status) {
        this.status = status;
    }

    public UUID getId() {
        return id;
    }

    public int getTableNo() {
        return tableNo;
    }

    public String getWaiterUsername() {
        return waiterUsername;
    }

    public UUID getWaiterId() {
        return waiterId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public List<OrderLineEmbeddable> getLines() {
        return lines;
    }
}
