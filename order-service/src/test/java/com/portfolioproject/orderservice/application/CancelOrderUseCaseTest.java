package com.portfolioproject.orderservice.application;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.application.commands.cancelorder.CancelOrderCommand;
import com.portfolioproject.orderservice.application.commands.cancelorder.CancelOrderUseCase;
import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.domain.repositories.OrderRepository;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Contract (new types the code must add):
//   OrderErrors.ORDER_NOT_FOUND
//   application/commands/cancelorder/CancelOrderCommand: record CancelOrderCommand(UUID orderId)
//   application/commands/cancelorder/CancelOrderUseCase(OrderRepository)
//       Result<Void> execute(CancelOrderCommand)
// Only a PLACED order can be cancelled (the aggregate decides); a failure saves nothing.
@ExtendWith(MockitoExtension.class)
class CancelOrderUseCaseTest {

    private static final UUID LATTE = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Mock
    private OrderRepository orders;

    private CancelOrderUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new CancelOrderUseCase(orders);
    }

    // an order as it comes from the database, already in the given status
    private OrderAggregate storedOrder(OrderStatus status) {
        OrderAggregate order = OrderAggregate.reconstitute(OrderID.create(), 5, UUID.randomUUID(), "waiter01", status,
                List.of(new OrderLine(LATTE, "Latte", new BigDecimal("90.00"), 1)));
        when(orders.findByID(any())).thenReturn(Optional.of(order));
        return order;
    }

    @Test
    void placedOrder_isCancelledAndSaved() {
        OrderAggregate order = storedOrder(OrderStatus.PLACED);

        Result<Void> result = useCase.execute(new CancelOrderCommand(order.getId().getOrderID()));

        assertThat(result.isSuccess()).isTrue();
        ArgumentCaptor<OrderAggregate> saved = ArgumentCaptor.forClass(OrderAggregate.class);
        verify(orders).save(saved.capture());
        assertThat(saved.getValue().getId().getOrderID()).isEqualTo(order.getId().getOrderID());
        assertThat(saved.getValue().getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void looksUpTheGivenOrderId() {
        OrderAggregate order = storedOrder(OrderStatus.PLACED);

        useCase.execute(new CancelOrderCommand(order.getId().getOrderID()));

        ArgumentCaptor<OrderID> asked = ArgumentCaptor.forClass(OrderID.class);
        verify(orders).findByID(asked.capture());
        assertThat(asked.getValue().getOrderID()).isEqualTo(order.getId().getOrderID());
    }

    @Test
    void unknownOrder_returnsOrderNotFound_savesNothing() {
        when(orders.findByID(any())).thenReturn(Optional.empty());

        Result<Void> result = useCase.execute(new CancelOrderCommand(UUID.randomUUID()));

        assertThat(result.getError()).isEqualTo(OrderErrors.ORDER_NOT_FOUND);
        verify(orders, never()).save(any());
    }

    @Test
    void orderAlreadyInKitchen_returnsInvalidTransition_savesNothing() {
        OrderAggregate order = storedOrder(OrderStatus.PREPARING);

        Result<Void> result = useCase.execute(new CancelOrderCommand(order.getId().getOrderID()));

        assertThat(result.getError()).isEqualTo(OrderErrors.INVALID_STATUS_TRANSITION);
        verify(orders, never()).save(any());
    }
}
