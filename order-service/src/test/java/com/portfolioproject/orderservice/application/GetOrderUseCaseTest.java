package com.portfolioproject.orderservice.application;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.application.queries.getorder.GetOrderQuery;
import com.portfolioproject.orderservice.application.queries.getorder.GetOrderQueryResponse;
import com.portfolioproject.orderservice.application.queries.getorder.GetOrderQueryUseCase;
import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.domain.repositories.OrderRepository;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

// Contract (new types the code must add):
//   application/queries/getorder/GetOrderQuery: record GetOrderQuery(UUID orderId)
//   application/queries/getorder/GetOrderQueryResponse:
//       record (UUID id, int tableNo, String waiterUsername, OrderStatus status, List<Line> lines, BigDecimal total)
//       with nested record Line(UUID menuItemId, String name, BigDecimal unitPrice, int quantity)
//   application/queries/getorder/GetOrderQueryUseCase(OrderRepository)
//       Result<GetOrderQueryResponse> execute(GetOrderQuery)
// Reads only: never saves.
@ExtendWith(MockitoExtension.class)
class GetOrderUseCaseTest {

    private static final UUID ESPRESSO = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID LATTE = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Mock
    private OrderRepository orders;

    private GetOrderQueryUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new GetOrderQueryUseCase(orders);
    }

    @Test
    void existingOrder_returnsItsFieldsLinesAndTotal() {
        OrderAggregate order = OrderAggregate.reconstitute(OrderID.create(), 5, UUID.randomUUID(), "waiter01",
                OrderStatus.PREPARING, List.of(
                        new OrderLine(LATTE, "Latte", new BigDecimal("90.00"), 2),
                        new OrderLine(ESPRESSO, "Espresso", new BigDecimal("60.00"), 1)));
        when(orders.findByID(any())).thenReturn(Optional.of(order));

        Result<GetOrderQueryResponse> result = useCase.execute(new GetOrderQuery(order.getId().getOrderID()));

        assertThat(result.isSuccess()).isTrue();
        GetOrderQueryResponse response = result.getValue();
        assertThat(response.id()).isEqualTo(order.getId().getOrderID());
        assertThat(response.tableNo()).isEqualTo(5);
        assertThat(response.waiterUsername()).isEqualTo("waiter01");
        assertThat(response.status()).isEqualTo(OrderStatus.PREPARING);
        assertThat(response.lines()).containsExactly(
                new GetOrderQueryResponse.Line(LATTE, "Latte", new BigDecimal("90.00"), 2),
                new GetOrderQueryResponse.Line(ESPRESSO, "Espresso", new BigDecimal("60.00"), 1));
        assertThat(response.total()).isEqualByComparingTo("240.00");
    }

    @Test
    void unknownOrder_returnsOrderNotFound() {
        when(orders.findByID(any())).thenReturn(Optional.empty());

        Result<GetOrderQueryResponse> result = useCase.execute(new GetOrderQuery(UUID.randomUUID()));

        assertThat(result.getError()).isEqualTo(OrderErrors.ORDER_NOT_FOUND);
    }
}
