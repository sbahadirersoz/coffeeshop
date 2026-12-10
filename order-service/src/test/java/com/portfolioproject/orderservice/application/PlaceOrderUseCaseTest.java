package com.portfolioproject.orderservice.application;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderCommand;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderCommandResponse;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderUseCase;
import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.application.ports.MenuCatalog;
import com.portfolioproject.orderservice.domain.repositories.OrderRepository;
import com.portfolioproject.orderservice.domain.valueobjects.menu.MenuItem;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// Contract (new types the code must add):
//   domain/valueobjects/menu/MenuItem:          record MenuItem(UUID id, String name, BigDecimal price)
//   application/ports/MenuCatalog:              Optional<MenuItem> findByID(UUID id)   (its only method)
//   application/commands/placeorder/PlaceOrderCommand:
//       record PlaceOrderCommand(int tableNo, UUID waiterId, String waiterUsername, List<Item> items)
//       with nested record Item(UUID menuItemId, int quantity)
//   application/commands/placeorder/PlaceOrderCommandResponse: record (UUID id, OrderStatus status, BigDecimal total)
//   application/commands/placeorder/PlaceOrderUseCase(MenuCatalog, OrderRepository)
//       Result<PlaceOrderCommandResponse> execute(PlaceOrderCommand)
// Name and price come from the menu, never from the client. Any failure saves nothing.
@ExtendWith(MockitoExtension.class)
class PlaceOrderUseCaseTest {

    private static final UUID ESPRESSO = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID LATTE = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID WAITER_ID = UUID.randomUUID();

    private static final Map<UUID, MenuItem> MENU = Map.of(
            ESPRESSO, new MenuItem(ESPRESSO, "Espresso", new BigDecimal("60.00")),
            LATTE, new MenuItem(LATTE, "Latte", new BigDecimal("90.00")));

    // fake menu instead of a mock: the test does not care in which order the use case checks things
    private static final MenuCatalog FAKE_MENU = id -> Optional.ofNullable(MENU.get(id));

    @Mock
    private OrderRepository orders;

    private PlaceOrderUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new PlaceOrderUseCase(FAKE_MENU, orders);
    }

    private static PlaceOrderCommand command(int tableNo, PlaceOrderCommand.Item... items) {
        return new PlaceOrderCommand(tableNo, WAITER_ID, "waiter01", List.of(items));
    }

    private static PlaceOrderCommand.Item item(UUID menuItemId, int quantity) {
        return new PlaceOrderCommand.Item(menuItemId, quantity);
    }

    private OrderAggregate savedOrder() {
        ArgumentCaptor<OrderAggregate> saved = ArgumentCaptor.forClass(OrderAggregate.class);
        verify(orders).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void valid_savesPlacedOrderWithMenuNamesAndPrices() {
        Result<PlaceOrderCommandResponse> result = useCase.execute(command(5, item(LATTE, 2), item(ESPRESSO, 1)));

        assertThat(result.isSuccess()).isTrue();
        OrderAggregate order = savedOrder();
        assertThat(order.getTableNo()).isEqualTo(5);
        assertThat(order.getWaiterId()).isEqualTo(WAITER_ID);
        assertThat(order.getWaiterUsername()).isEqualTo("waiter01");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(order.getLines()).containsExactly(
                new OrderLine(LATTE, "Latte", new BigDecimal("90.00"), 2),
                new OrderLine(ESPRESSO, "Espresso", new BigDecimal("60.00"), 1));
    }

    @Test
    void valid_returnsIdStatusAndTotalOfSavedOrder() {
        // 2 x 90.00 + 1 x 60.00 = 240.00
        PlaceOrderCommandResponse response = useCase.execute(command(5, item(LATTE, 2), item(ESPRESSO, 1))).getValue();

        OrderAggregate order = savedOrder();
        assertThat(response.id()).isEqualTo(order.getId().getOrderID());
        assertThat(response.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(response.total()).isEqualByComparingTo("240.00");
    }

    @Test
    void unknownMenuItem_returnsMenuItemNotFound_savesNothing() {
        Result<PlaceOrderCommandResponse> result = useCase.execute(command(5, item(LATTE, 1), item(UUID.randomUUID(), 1)));

        assertThat(result.getError()).isEqualTo(OrderErrors.MENU_ITEM_NOT_FOUND);
        verify(orders, never()).save(any());
    }

    // client left out "menuItemId": must be a 400 failure, not a 500 from findById(null)
    @Test
    void missingMenuItemId_returnsMenuItemNotFound_savesNothing() {
        Result<PlaceOrderCommandResponse> result = useCase.execute(command(5, item(LATTE, 1), item(null, 1)));

        assertThat(result.getError()).isEqualTo(OrderErrors.MENU_ITEM_NOT_FOUND);
        verify(orders, never()).save(any());
    }

    // client sent "items":[null]
    @Test
    void nullItem_returnsMenuItemNotFound_savesNothing() {
        var cmd = new PlaceOrderCommand(5, WAITER_ID, "waiter01", Arrays.asList(item(LATTE, 1), null));

        Result<PlaceOrderCommandResponse> result = useCase.execute(cmd);

        assertThat(result.getError()).isEqualTo(OrderErrors.MENU_ITEM_NOT_FOUND);
        verify(orders, never()).save(any());
    }

    @Test
    void zeroQuantity_returnsQuantityError_savesNothing() {
        Result<PlaceOrderCommandResponse> result = useCase.execute(command(5, item(LATTE, 0)));

        assertThat(result.getError()).isEqualTo(OrderErrors.ITEM_QUANTITY_CANT_BE_ZERO_OR_NEGATIVE);
        verify(orders, never()).save(any());
    }

    @Test
    void noItems_returnsAtLeastOneLineError_savesNothing() {
        Result<PlaceOrderCommandResponse> result = useCase.execute(command(5));

        assertThat(result.getError()).isEqualTo(OrderErrors.FOR_PLACE_A_ORDER_NEEDS_AT_LEAST_ONE_ORDER_LINE);
        verify(orders, never()).save(any());
    }

    @Test
    void invalidTable_returnsTableError_savesNothing() {
        Result<PlaceOrderCommandResponse> result = useCase.execute(command(0, item(LATTE, 1)));

        assertThat(result.getError()).isEqualTo(OrderErrors.TABLE_NUMBER_INVALID);
        verify(orders, never()).save(any());
    }
}
