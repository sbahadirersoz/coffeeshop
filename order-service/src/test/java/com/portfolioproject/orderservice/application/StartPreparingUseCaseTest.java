package com.portfolioproject.orderservice.application;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.application.commands.startpreparing.StartPreparingUseCase;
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

// Contract:
//   application/commands/startpreparing/StartPreparingUseCase(OrderRepository)
//       @Transactional Result<Void> execute(UUID orderId)
// The kitchen started the ticket: PLACED -> PREPARING. A failure saves nothing.
@ExtendWith(MockitoExtension.class)
class StartPreparingUseCaseTest {

    private static final UUID LATTE = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Mock
    private OrderRepository orders;

    private StartPreparingUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new StartPreparingUseCase(orders);
    }

    private OrderAggregate storedOrder(OrderStatus status) {
        OrderAggregate order = OrderAggregate.reconstitute(OrderID.create(), 5, UUID.randomUUID(), "waiter01", status,
                List.of(new OrderLine(LATTE, "Latte", new BigDecimal("90.00"), 1)));
        when(orders.findByID(any())).thenReturn(Optional.of(order));
        return order;
    }

    @Test
    void startPreparing_placed_savesPreparing() {
        OrderAggregate order = storedOrder(OrderStatus.PLACED);

        Result<Void> result = useCase.execute(order.getId().getOrderID());

        assertThat(result.isSuccess()).isTrue();
        ArgumentCaptor<OrderAggregate> saved = ArgumentCaptor.forClass(OrderAggregate.class);
        verify(orders).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(OrderStatus.PREPARING);
    }

    @Test
    void startPreparing_onCancelledOrder_returnsInvalidTransition() {
        OrderAggregate order = storedOrder(OrderStatus.CANCELLED);

        Result<Void> result = useCase.execute(order.getId().getOrderID());

        assertThat(result.getError()).isEqualTo(OrderErrors.INVALID_STATUS_TRANSITION);
        verify(orders, never()).save(any());
    }

    @Test
    void startPreparing_unknown_returnsNotFound() {
        when(orders.findByID(any())).thenReturn(Optional.empty());

        Result<Void> result = useCase.execute(UUID.randomUUID());

        assertThat(result.getError()).isEqualTo(OrderErrors.ORDER_NOT_FOUND);
        verify(orders, never()).save(any());
    }
}
