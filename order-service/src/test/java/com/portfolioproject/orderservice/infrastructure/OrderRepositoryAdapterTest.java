package com.portfolioproject.orderservice.infrastructure;

import com.portfolioproject.orderservice.TestcontainersConfig;
import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.repositories.OrderRepository;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import com.portfolioproject.orderservice.infrastructure.adapters.OrderRepositoryAdapter;
import com.portfolioproject.orderservice.infrastructure.mapper.OrderMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Real Postgres (Testcontainers) + Flyway schema (with menu seed) + ddl-auto: validate.
// @DataJpaTest rolls back after each test, so every test starts with no orders.
@DataJpaTest
@Import({TestcontainersConfig.class, OrderRepositoryAdapter.class, OrderMapper.class})
class OrderRepositoryAdapterTest {

    // ids seeded by V1__create_orders_and_menu.sql; order_lines.menu_item_id must point at a real menu row
    private static final UUID ESPRESSO = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID LATTE = UUID.fromString("00000000-0000-0000-0000-000000000003");

    private static final UUID WAITER_A = UUID.randomUUID();
    private static final UUID WAITER_B = UUID.randomUUID();

    @Autowired
    private OrderRepository repository;

    @Autowired
    private EntityManager em;

    // flush = write SQL now, clear = forget cached entities, so the next read really hits the database
    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    // prices with scale 2, like NUMERIC(8,2): BigDecimal("90.00") is not equal() to BigDecimal("90")
    private static OrderLine line(UUID menuItemId, String name, String price, int quantity) {
        return OrderLine.create(menuItemId, name, new BigDecimal(price), quantity).getValue();
    }

    private static OrderAggregate order(int tableNo, UUID waiterId) {
        return OrderAggregate.place(tableNo, waiterId, "waiter01",
                List.of(line(LATTE, "Latte", "90.00", 1))).getValue();
    }

    private static OrderAggregate preparing(int tableNo, UUID waiterId) {
        OrderAggregate order = order(tableNo, waiterId);
        order.startPreparing();
        return order;
    }

    private static OrderAggregate cancelled(int tableNo, UUID waiterId) {
        OrderAggregate order = order(tableNo, waiterId);
        order.cancel();
        return order;
    }

    private static List<UUID> ids(List<OrderAggregate> orders) {
        return orders.stream().map(o -> o.getId().getOrderID()).toList();
    }

    private static UUID id(OrderAggregate order) {
        return order.getId().getOrderID();
    }

    private long orderRows() {
        return em.createQuery("select count(o) from OrderEntity o", Long.class).getSingleResult();
    }

    // --- save + findByID ---

    @Test
    void save_thenFindById_returnsSameOrderWithLinesInOrder() {
        List<OrderLine> lines = List.of(
                line(LATTE, "Latte", "90.00", 2),
                line(ESPRESSO, "Espresso", "60.00", 1));
        OrderAggregate placed = OrderAggregate.place(5, WAITER_A, "waiter01", lines).getValue();

        repository.save(placed);
        flushAndClear();

        OrderAggregate found = repository.findByID(placed.getId()).orElseThrow();
        assertThat(id(found)).isEqualTo(id(placed));
        assertThat(found.getTableNo()).isEqualTo(5);
        assertThat(found.getWaiterId()).isEqualTo(WAITER_A);
        assertThat(found.getWaiterUsername()).isEqualTo("waiter01");
        assertThat(found.getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(found.getLines()).containsExactlyElementsOf(lines);
        assertThat(found.total()).isEqualByComparingTo("240.00");
    }

    @Test
    void findById_unknownId_isEmpty() {
        assertThat(repository.findByID(OrderID.create())).isEmpty();
    }

    @Test
    void findById_loadedOrder_hasNoEvents() {
        OrderAggregate placed = order(5, WAITER_A);
        repository.save(placed);
        flushAndClear();

        assertThat(repository.findByID(placed.getId()).orElseThrow().getDomainEvents()).isEmpty();
    }

    // --- save an existing order (update) ---

    @Test
    void save_afterCancel_updatesStatusInsteadOfInsertingAgain() {
        OrderAggregate placed = order(5, WAITER_A);
        repository.save(placed);
        flushAndClear();

        OrderAggregate loaded = repository.findByID(placed.getId()).orElseThrow();
        loaded.cancel();
        repository.save(loaded);
        flushAndClear();

        assertThat(repository.findByID(placed.getId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(orderRows()).isEqualTo(1);
    }

    @Test
    void save_twiceThroughKitchenFlow_keepsLines() {
        OrderAggregate placed = order(5, WAITER_A);
        repository.save(placed);
        flushAndClear();

        OrderAggregate loaded = repository.findByID(placed.getId()).orElseThrow();
        loaded.startPreparing();
        repository.save(loaded);
        flushAndClear();
        loaded = repository.findByID(placed.getId()).orElseThrow();
        loaded.markReady();
        repository.save(loaded);
        flushAndClear();

        OrderAggregate found = repository.findByID(placed.getId()).orElseThrow();
        assertThat(found.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(found.getLines()).containsExactlyElementsOf(placed.getLines());
    }

    // --- queries ---

    @Test
    void findOpenOrdersByTable_returnsOnlyNotPaidNotCancelledOrdersOfThatTable() {
        OrderAggregate open1 = order(5, WAITER_A);
        OrderAggregate open2 = preparing(5, WAITER_B);
        repository.save(open1);
        repository.save(open2);
        repository.save(cancelled(5, WAITER_A));
        repository.save(order(6, WAITER_A));
        flushAndClear();

        assertThat(ids(repository.findOpenOrdersByTable(5))).containsExactlyInAnyOrder(id(open1), id(open2));
    }

    @Test
    void findOpenOrdersByTable_noOrders_isEmptyList() {
        assertThat(repository.findOpenOrdersByTable(5)).isEmpty();
    }

    @Test
    void findByWaiterID_returnsOnlyThatWaitersOrders() {
        OrderAggregate a1 = order(5, WAITER_A);
        OrderAggregate a2 = order(6, WAITER_A);
        repository.save(a1);
        repository.save(a2);
        repository.save(order(7, WAITER_B));
        flushAndClear();

        assertThat(ids(repository.findByWaiterID(WAITER_A))).containsExactlyInAnyOrder(id(a1), id(a2));
    }

    @Test
    void findByOrderStatus_returnsOnlyOrdersInThatStatus() {
        OrderAggregate p = preparing(5, WAITER_A);
        repository.save(p);
        repository.save(order(6, WAITER_A));
        repository.save(cancelled(7, WAITER_A));
        flushAndClear();

        assertThat(ids(repository.findByOrderStatus(OrderStatus.PREPARING))).containsExactly(id(p));
    }
}
