package com.portfolioproject.kitchenservice.domain;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.errors.KitchenErrors;
import com.portfolioproject.kitchenservice.domain.events.TicketPreparingEvent;
import com.portfolioproject.kitchenservice.domain.events.TicketReadyEvent;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Contract: TicketAggregate.create(UUID orderId, int tableNo, List<TicketLine> lines, Instant receivedAt)
// returns TicketAggregate: status NEW, no events, no checks (order-service already validated the order).
// The ticket id is the order id, so getOrderId() returns the UUID it was created with.
// TicketAggregate.reconstitute(UUID orderId, int tableNo, List<TicketLine> lines,Instant receivedAt,TicketStatus status)
// rebuilds a stored ticket as-is: status as given, no events.
// Transitions return Result<Void>; a wrong one fails with KitchenErrors.INVALID_STATUS_TRANSITION
// (code "Kitchen.Ticket.Status.Invalid") and leaves status and events unchanged:
//   NEW -> PREPARING (start, adds TicketPreparingEvent) -> READY (markReady, adds TicketReadyEvent)
//   NEW | PREPARING -> CANCELLED (cancel, no event)
// Each event exposes getOrderId() returning the ticket's UUID.
class TicketAggregateTest {

    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final Instant RECEIVED_AT = Instant.parse("2026-12-11T10:00:00Z");
    private static final List<TicketLine> LINES = List.of(new TicketLine("Latte", 2), new TicketLine("Cookie", 1));

    private static TicketAggregate newTicket() {
        return TicketAggregate.create(ORDER_ID, 5, LINES, RECEIVED_AT);

    }

    private static TicketAggregate stored(TicketStatus status) {
        return TicketAggregate.reconstitute(ORDER_ID, 5, LINES, RECEIVED_AT,status);
    }

    private static void assertInvalidTransition(Result<Void> result, TicketAggregate ticket, TicketStatus unchanged) {
        assertThat(result.isFailure()).isTrue();
        assertThat(result.getError()).isEqualTo(KitchenErrors.INVALID_STATUS_TRANSITION);
        assertThat(result.getError().code()).isEqualTo("Kitchen.Ticket.Status.Invalid");
        assertThat(ticket.getStatus()).isEqualTo(unchanged);
        assertThat(ticket.getDomainEvents()).isEmpty();
    }

    // --- create ---

    @Test
    void create_isNewWithoutEvents() {
        TicketAggregate ticket = newTicket();

        assertThat(ticket.getOrderId()).isEqualTo(ORDER_ID);
        assertThat(ticket.getTableNo()).isEqualTo(5);
        assertThat(ticket.getLines()).containsExactlyElementsOf(LINES);
        assertThat(ticket.getReceivedAt()).isEqualTo(RECEIVED_AT);
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.NEW);
        assertThat(ticket.getDomainEvents()).isEmpty();
    }

    // --- start ---

    @Test
    void start_fromNew_isPreparingWithEvent() {
        TicketAggregate ticket = newTicket();

        Result<Void> result = ticket.start();

        assertThat(result.isSuccess()).isTrue();
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.PREPARING);
        assertThat(ticket.getDomainEvents()).singleElement().isInstanceOf(TicketPreparingEvent.class);
        assertThat(((TicketPreparingEvent) ticket.getDomainEvents().getFirst()).getOrderId()).isEqualTo(ORDER_ID);
    }

    @Test
    void start_twice_returnsInvalidTransition() {
        TicketAggregate ticket = stored(TicketStatus.PREPARING);

        assertInvalidTransition(ticket.start(), ticket, TicketStatus.PREPARING);
    }

    @Test
    void start_afterCancel_returnsInvalidTransition() {
        TicketAggregate ticket = stored(TicketStatus.CANCELLED);

        assertInvalidTransition(ticket.start(), ticket, TicketStatus.CANCELLED);
    }

    // --- markReady ---

    @Test
    void markReady_fromNew_returnsInvalidTransition() {
        TicketAggregate ticket = newTicket();

        assertInvalidTransition(ticket.markReady(), ticket, TicketStatus.NEW);
    }

    @Test
    void markReady_fromPreparing_isReadyWithEvent() {
        TicketAggregate ticket = stored(TicketStatus.PREPARING);

        Result<Void> result = ticket.markReady();

        assertThat(result.isSuccess()).isTrue();
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.READY);
        assertThat(ticket.getDomainEvents()).singleElement().isInstanceOf(TicketReadyEvent.class);
        assertThat(((TicketReadyEvent) ticket.getDomainEvents().getFirst()).getOrderId()).isEqualTo(ORDER_ID);
    }

    // --- cancel ---

    @Test
    void cancel_fromNew_isCancelled() {
        TicketAggregate ticket = newTicket();

        assertThat(ticket.cancel().isSuccess()).isTrue();
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.CANCELLED);
        assertThat(ticket.getDomainEvents()).isEmpty();
    }

    @Test
    void cancel_fromPreparing_isCancelled() {
        TicketAggregate ticket = stored(TicketStatus.PREPARING);

        assertThat(ticket.cancel().isSuccess()).isTrue();
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.CANCELLED);
        assertThat(ticket.getDomainEvents()).isEmpty();
    }

    @Test
    void cancel_fromReady_returnsInvalidTransition() {
        TicketAggregate ticket = stored(TicketStatus.READY);

        assertInvalidTransition(ticket.cancel(), ticket, TicketStatus.READY);
    }
}
