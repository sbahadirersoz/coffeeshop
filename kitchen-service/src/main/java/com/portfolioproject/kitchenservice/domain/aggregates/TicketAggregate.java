package com.portfolioproject.kitchenservice.domain.aggregates;

import com.portfolioproject.commonshared.Abstracts.AggregateRoot;
import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.domain.errors.KitchenErrors;
import com.portfolioproject.kitchenservice.domain.events.TicketPreparingEvent;
import com.portfolioproject.kitchenservice.domain.events.TicketReadyEvent;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketID;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.success;

public class TicketAggregate extends AggregateRoot<TicketID>

{

    private int tableNo;
    private List<TicketLine> lines;
    private Instant receivedAt;
    private TicketStatus status;

    private TicketAggregate(TicketID id,  int tableNo, List<TicketLine> lines, Instant receivedAt, TicketStatus status) {
        super(id);
        this.tableNo = tableNo;
        this.lines = lines;
        this.receivedAt = receivedAt;
        this.status = status;
    }

    public static TicketAggregate create(UUID orderId, int tableNo, List<TicketLine>ticketLines, Instant receivedAt)
    {
        TicketID ticketID = TicketID.createFromUUID(orderId);
        return new TicketAggregate(ticketID,tableNo,ticketLines,receivedAt,TicketStatus.NEW);
    }
    public static TicketAggregate reconstitute(UUID orderId, int tableNo, List<TicketLine>ticketLines, Instant receivedAt, TicketStatus status)
    {
        TicketID ticketID = TicketID.createFromUUID(orderId);
        return new TicketAggregate(ticketID,tableNo,ticketLines,receivedAt,status);
    }
    public UUID getOrderId() {
        return getId().getTicketID();
    }

    public int getTableNo() {
        return tableNo;
    }

    public List<TicketLine> getLines() {
        return Collections.unmodifiableList(lines);
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Result<Void>start()
    {
        Result<Void> voidResult = statusTransition(TicketStatus.NEW, TicketStatus.PREPARING);
        if (voidResult.isSuccess()) addEvent(new TicketPreparingEvent(getId().getTicketID()));
        return voidResult;
    }

    public Result<Void>cancel() {
        return (status != TicketStatus.NEW && status != TicketStatus.PREPARING) ?
                Result.failure(KitchenErrors.INVALID_STATUS_TRANSITION):
                statusTransition(status, TicketStatus.CANCELLED);
    }
    public Result<Void>markReady()
    {
        Result<Void> voidResult = statusTransition(TicketStatus.PREPARING, TicketStatus.READY);
        if (voidResult.isSuccess()) addEvent(new TicketReadyEvent(getId().getTicketID()));
        return voidResult;
    }

    private Result<Void> statusTransition(TicketStatus from,TicketStatus to)
    {
        if (!from.equals(this.status)) return Result.failure(KitchenErrors.INVALID_STATUS_TRANSITION);
        status  =  to;
        return success();
    }


}
