package com.portfolioproject.orderservice.domain;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.domain.events.OrderCancelledEvent;
import com.portfolioproject.orderservice.domain.events.OrderPlacedEvent;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.portfolioproject.orderservice.domain.constraints.TableNumberConstraints.MAX_TABLE_NUMBER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Contract: OrderAggregate.place(int tableNo, UUID waiterId, String waiterUsername, List<OrderLine> lines)
// returns Result<OrderAggregate>: 0 < tableNo <= MAX_TABLE_NUMBER, at least one line; a new order is PLACED and records one OrderPlacedEvent.
// Transitions return Result<Void>; a wrong one fails with INVALID_STATUS_TRANSITION and leaves the status unchanged:
//   PLACED -> PREPARING (startPreparing) -> READY (markReady) -> PAID (markPaid);  PLACED -> CANCELLED (cancel).
// OrderAggregate.reconstitute(OrderID id, int tableNo, UUID waiterId, String waiterUsername, OrderStatus status, List<OrderLine> lines)
// returns OrderAggregate: rebuilds a stored order as-is: no checks, no event, status as given.
class OrderAggregateTest {

    private static final UUID WAITER_ID = UUID.randomUUID();

    private static OrderLine line(String name, String price, int quantity) {
        return OrderLine.create(UUID.randomUUID(), name, new BigDecimal(price), quantity).getValue();
    }

    private static OrderAggregate placed() {
        return OrderAggregate.place(5, WAITER_ID, "waiter01", List.of(line("Latte", "45.50", 2))).getValue();
    }

    // --- place ---

    @Test
    void place_valid_isPlacedWithWaiterSnapshot() {
        List<OrderLine> lines = List.of(line("Latte", "45.50", 2), line("Cookie", "30.00", 1));

        Result<OrderAggregate> result = OrderAggregate.place(5, WAITER_ID, "waiter01", lines);

        assertThat(result.isSuccess()).isTrue();
        OrderAggregate order = result.getValue();
        assertThat(order.getId()).isNotNull();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(order.getTableNo()).isEqualTo(5);
        assertThat(order.getWaiterId()).isEqualTo(WAITER_ID);
        assertThat(order.getWaiterUsername()).isEqualTo("waiter01");
        assertThat(order.getLines()).containsExactlyElementsOf(lines);
    }

    @Test
    void place_recordsOneOrderPlacedEvent() {
        OrderAggregate order = placed();

        assertThat(order.getDomainEvents()).hasSize(1);
        assertThat(order.getDomainEvents().getFirst()).isInstanceOf(OrderPlacedEvent.class);
        OrderPlacedEvent event = (OrderPlacedEvent) order.getDomainEvents().getFirst();
        assertThat(event.getOrderID()).isEqualTo(order.getId());
    }

    @Test
    void place_twice_givesDifferentIds() {
        assertThat(placed().getId()).isNotEqualTo(placed().getId());
    }

    @Test
    void place_tableNoZero_fails() {
        Result<OrderAggregate> result = OrderAggregate.place(0, WAITER_ID, "waiter01", List.of(line("Latte", "45.50", 1)));

        assertThat(result.isFailure()).isTrue();
        assertThat(result.getError()).isEqualTo(OrderErrors.TABLE_NUMBER_INVALID);
    }

    @Test
    void place_negativeTableNo_fails() {
        Result<OrderAggregate> result = OrderAggregate.place(-1, WAITER_ID, "waiter01", List.of(line("Latte", "45.50", 1)));

        assertThat(result.getError()).isEqualTo(OrderErrors.TABLE_NUMBER_INVALID);
    }

    @Test
    void place_lastTable_isAllowed() {
        Result<OrderAggregate> result = OrderAggregate.place(MAX_TABLE_NUMBER, WAITER_ID, "waiter01", List.of(line("Latte", "45.50", 1)));

        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    void place_tableNoOverMax_fails() {
        Result<OrderAggregate> result = OrderAggregate.place(MAX_TABLE_NUMBER + 1, WAITER_ID, "waiter01", List.of(line("Latte", "45.50", 1)));

        assertThat(result.getError()).isEqualTo(OrderErrors.TABLE_NUMBER_OVER_MAX_TABLE_NUMBER);
    }

    @Test
    void place_noLines_fails() {
        Result<OrderAggregate> result = OrderAggregate.place(5, WAITER_ID, "waiter01", List.of());

        assertThat(result.getError()).isEqualTo(OrderErrors.FOR_PLACE_A_ORDER_NEEDS_AT_LEAST_ONE_ORDER_LINE);
    }

    @Test
    void place_nullLines_fails() {
        Result<OrderAggregate> result = OrderAggregate.place(5, WAITER_ID, "waiter01", null);

        assertThat(result.getError()).isEqualTo(OrderErrors.FOR_PLACE_A_ORDER_NEEDS_AT_LEAST_ONE_ORDER_LINE);
    }

    @Test
    void place_copiesLines_soCallerCannotChangeTheOrder() {
        List<OrderLine> lines = new ArrayList<>(List.of(line("Latte", "45.50", 1)));
        OrderAggregate order = OrderAggregate.place(5, WAITER_ID, "waiter01", lines).getValue();

        lines.add(line("Cookie", "30.00", 1));

        assertThat(order.getLines()).hasSize(1);
        assertThatThrownBy(() -> order.getLines().add(line("Tea", "20.00", 1)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void total_isSumOfPriceTimesQuantity() {
        // 2 x 45.50 + 1 x 30.00 = 121.00
        OrderAggregate order = OrderAggregate.place(5, WAITER_ID, "waiter01",
                List.of(line("Latte", "45.50", 2), line("Cookie", "30.00", 1))).getValue();

        assertThat(order.total()).isEqualByComparingTo("121.00");
    }

    // --- transitions: happy path ---

    @Test
    void fullFlow_placedToPaid() {
        OrderAggregate order = placed();

        assertThat(order.startPreparing().isSuccess()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PREPARING);
        assertThat(order.markReady().isSuccess()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(order.markPaid().isSuccess()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void cancel_whenPlaced_isCancelled() {
        OrderAggregate order = placed();

        assertThat(order.cancel().isSuccess()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    // --- transitions: rejected ---

    @Test
    void cancel_afterKitchenStarted_failsAndKeepsStatus() {
        OrderAggregate order = placed();
        order.startPreparing();

        Result<Void> result = order.cancel();

        assertThat(result.getError()).isEqualTo(OrderErrors.INVALID_STATUS_TRANSITION);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PREPARING);
    }

    @Test
    void markReady_withoutPreparing_fails() {
        OrderAggregate order = placed();

        assertThat(order.markReady().getError()).isEqualTo(OrderErrors.INVALID_STATUS_TRANSITION);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);
    }

    @Test
    void markPaid_beforeReady_fails() {
        OrderAggregate order = placed();
        order.startPreparing();

        assertThat(order.markPaid().getError()).isEqualTo(OrderErrors.INVALID_STATUS_TRANSITION);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PREPARING);
    }

    @Test
    void startPreparing_afterCancel_fails() {
        OrderAggregate order = placed();
        order.cancel();

        assertThat(order.startPreparing().getError()).isEqualTo(OrderErrors.INVALID_STATUS_TRANSITION);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void cancel_twice_secondFails() {
        OrderAggregate order = placed();
        order.cancel();

        assertThat(order.cancel().getError()).isEqualTo(OrderErrors.INVALID_STATUS_TRANSITION);
    }

    // --- reconstitute ---

    private static OrderAggregate stored(int tableNo, OrderStatus status) {
        return OrderAggregate.reconstitute(OrderID.create(), tableNo, WAITER_ID, "waiter01", status,
                List.of(line("Latte", "45.50", 2)));
    }

    @Test
    void reconstitute_keepsEveryStoredField() {
        OrderID id = OrderID.create();
        List<OrderLine> lines = List.of(line("Latte", "45.50", 2), line("Cookie", "30.00", 1));

        OrderAggregate order = OrderAggregate.reconstitute(id, 7, WAITER_ID, "waiter01", OrderStatus.READY, lines);

        assertThat(order.getId()).isSameAs(id);
        assertThat(order.getTableNo()).isEqualTo(7);
        assertThat(order.getWaiterId()).isEqualTo(WAITER_ID);
        assertThat(order.getWaiterUsername()).isEqualTo("waiter01");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(order.getLines()).containsExactlyElementsOf(lines);
    }

    @Test
    void reconstitute_recordsNoEvent() {
        // the order was placed long ago; an event here would send it to the kitchen again
        assertThat(stored(5, OrderStatus.PLACED).getDomainEvents()).isEmpty();
    }

    @Test
    void reconstitute_cancelledOrder_cannotBeCancelledAgain() {
        OrderAggregate order = stored(5, OrderStatus.CANCELLED);

        assertThat(order.cancel().getError()).isEqualTo(OrderErrors.INVALID_STATUS_TRANSITION);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void reconstitute_preparingOrder_continuesFromStoredStatus() {
        OrderAggregate order = stored(5, OrderStatus.PREPARING);

        assertThat(order.markReady().isSuccess()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.READY);
    }

    @Test
    void reconstitute_skipsPlaceRules_soOldRowsStillLoad() {
        // a table that was valid when stored must load even if MAX_TABLE_NUMBER is lowered later
        OrderAggregate order = stored(MAX_TABLE_NUMBER + 1, OrderStatus.PLACED);

        assertThat(order.getTableNo()).isEqualTo(MAX_TABLE_NUMBER + 1);
    }

    // --- events for the kitchen (Task 7) ---
    // OrderPlacedEvent carries getOrderID(), getTableNo(), getLines(); OrderCancelledEvent carries getOrderID().

    @Test
    void place_eventCarriesTableAndLines() {
        List<OrderLine> lines = List.of(line("Latte", "45.50", 2), line("Cookie", "30.00", 1));

        OrderAggregate order = OrderAggregate.place(7, WAITER_ID, "waiter01", lines).getValue();

        OrderPlacedEvent event = (OrderPlacedEvent) order.getDomainEvents().getFirst();
        assertThat(event.getOrderID()).isEqualTo(order.getId());
        assertThat(event.getTableNo()).isEqualTo(7);
        assertThat(event.getLines()).containsExactlyElementsOf(lines);
    }

    @Test
    void cancel_addsOrderCancelledEvent() {
        OrderID id = OrderID.create();
        OrderAggregate order = OrderAggregate.reconstitute(id, 5, WAITER_ID, "waiter01",
                OrderStatus.PLACED, List.of(line("Latte", "45.50", 2)));

        order.cancel();

        assertThat(order.getDomainEvents()).hasSize(1);
        OrderCancelledEvent event = (OrderCancelledEvent) order.getDomainEvents().getFirst();
        assertThat(event.getOrderID()).isEqualTo(id);
    }

    @Test
    void cancel_invalid_addsNoEvent() {
        OrderAggregate order = OrderAggregate.reconstitute(OrderID.create(), 5, WAITER_ID, "waiter01",
                OrderStatus.PREPARING, List.of(line("Latte", "45.50", 2)));

        Result<Void> result = order.cancel();

        assertThat(result.isFailure()).isTrue();
        assertThat(order.getDomainEvents()).isEmpty();
    }
}
