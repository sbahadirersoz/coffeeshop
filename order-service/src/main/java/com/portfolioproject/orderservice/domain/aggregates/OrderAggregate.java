package com.portfolioproject.orderservice.domain.aggregates;

import com.portfolioproject.commonshared.Abstracts.AggregateRoot;
import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.domain.events.OrderCancelledEvent;
import com.portfolioproject.orderservice.domain.events.OrderPlacedEvent;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.failure;
import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.success;
import static com.portfolioproject.orderservice.domain.constraints.TableNumberConstraints.MAX_TABLE_NUMBER;
import static com.portfolioproject.orderservice.domain.error.OrderErrors.*;
import static com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus.*;

public class OrderAggregate extends AggregateRoot<OrderID> {
    private int tableNo;
    private UUID waiterId;
    private String waiterUsername;
    private OrderStatus status;
    private List<OrderLine> lines;

    private OrderAggregate(OrderID id, int tableNo, UUID waiterId, String waiterUsername, OrderStatus status, List<OrderLine> lines) {
        super(id);
        this.tableNo = tableNo;
        this.waiterId = waiterId;
        this.waiterUsername = waiterUsername;
        this.status = status;
        this.lines = List.copyOf(lines);
    }

    public static Result<OrderAggregate> place(int tableNo, UUID waiterId, String waiterUsername, List<OrderLine> lines) {
        if (lines == null || lines.isEmpty()) return failure(FOR_PLACE_A_ORDER_NEEDS_AT_LEAST_ONE_ORDER_LINE);
        if (tableNo > MAX_TABLE_NUMBER) return failure(TABLE_NUMBER_OVER_MAX_TABLE_NUMBER);
        if (tableNo <= 0) return failure(TABLE_NUMBER_INVALID);
        var createdId = OrderID.create();
        var orderAggregate = new OrderAggregate(createdId, tableNo, waiterId, waiterUsername, PLACED, lines);
        orderAggregate.addEvent(OrderPlacedEvent.create(createdId, tableNo, lines));
        return Result.success(orderAggregate);
    }

    public static OrderAggregate reconstitute(OrderID id, int tableNo, UUID waiterId, String waiterUsername,
                                              OrderStatus status, List<OrderLine> lines) {
        return new OrderAggregate(id, tableNo, waiterId, waiterUsername, status, lines);
    }


    public BigDecimal total() {
        return lines.stream()
                .map(line -> line.unitPrice().multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Result<Void> startPreparing() {
        return statusTransition(PLACED, PREPARING);

    }

    public Result<Void> markReady() {
        return statusTransition(PREPARING, READY);
    }

    public Result<Void> markPaid() {

        return statusTransition(READY, PAID);

    }

    public Result<Void> cancel() {
        var result = statusTransition(PLACED, CANCELLED);
        if (result.isFailure()) return failure(result.getError());
        addEvent(OrderCancelledEvent.create(getId()));
        return success();
    }


    private Result<Void> statusTransition(OrderStatus from, OrderStatus to) {
        if (!from.equals(this.status)) return failure(INVALID_STATUS_TRANSITION);
        status = to;
        return Result.success();

    }


    //Getters
    public int getTableNo() {
        return tableNo;
    }

    public UUID getWaiterId() {
        return waiterId;
    }

    public String getWaiterUsername() {
        return waiterUsername;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public List<OrderLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
