package com.portfolioproject.orderservice.infrastructure.messaging;

import com.portfolioproject.orderservice.TestcontainersConfig;
import com.portfolioproject.orderservice.application.commands.cancelorder.CancelOrderCommand;
import com.portfolioproject.orderservice.application.commands.cancelorder.CancelOrderUseCase;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderCommand;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderUseCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Contract (order-service -> kitchen-service):
//   infrastructure/messaging/OrderEventsPublisher listens to the order's domain events with
//   @TransactionalEventListener(phase = AFTER_COMMIT) and sends to exchange "coffeeshop.events":
//     OrderPlacedEvent    -> routing key "order.placed",    body {"orderId","tableNo","lines":[{"name","quantity"}]}
//     OrderCancelledEvent -> routing key "order.cancelled", body {"orderId"}
//   messages/: own records, no unitPrice (the kitchen does not need prices)
//   MessagingConfig: exchange, queue "order.kitchen-events" bound to "kitchen.*", JacksonJsonMessageConverter bean
//   TestcontainersConfig: add a RabbitMQContainer bean (same as kitchen-service)
// Not @Transactional: a test transaction rolls back, so AFTER_COMMIT would never fire.
@SpringBootTest
@Import(TestcontainersConfig.class)
class OrderMessagingTest {

    private static final long WAIT_MS = 5_000;
    // seeded by V1__create_orders_and_menu.sql
    private static final UUID LATTE = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private AmqpAdmin admin;

    @Autowired
    private JsonMapper json;

    @Autowired
    private PlaceOrderUseCase placeOrder;

    @Autowired
    private CancelOrderUseCase cancelOrder;

    // stands in for kitchen-service's queue: sees everything the order service publishes
    private Queue spy;

    @BeforeEach
    void declareSpyQueue() {
        // durable because RabbitMQ 4 refuses transient shared queues; deleted after each test
        spy = new Queue("test." + UUID.randomUUID(), true);
        admin.declareQueue(spy);
        admin.declareBinding(BindingBuilder.bind(spy).to(new TopicExchange("coffeeshop.events")).with("order.#"));
    }

    @AfterEach
    void deleteSpyQueue() {
        admin.deleteQueue(spy.getName());
    }

    private UUID placeLatteOrder(int tableNo) {
        return placeOrder.execute(new PlaceOrderCommand(tableNo, UUID.randomUUID(), "waiter01",
                List.of(new PlaceOrderCommand.Item(LATTE, 2)))).getValue().id();
    }

    private JsonNode receive(String routingKey) {
        Message message = rabbit.receive(spy.getName(), WAIT_MS);
        assertThat(message).as("message on %s", routingKey).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(routingKey);
        assertThat(message.getMessageProperties().getContentType()).isEqualTo("application/json");
        return json.readTree(message.getBody());
    }

    @Test
    void placeOrder_publishesOrderPlaced() {
        UUID orderId = placeLatteOrder(5);

        JsonNode body = receive("order.placed");
        assertThat(body.get("orderId").asString()).isEqualTo(orderId.toString());
        assertThat(body.get("tableNo").asInt()).isEqualTo(5);
        assertThat(body.get("lines")).hasSize(1);
        assertThat(body.get("lines").get(0).get("name").asString()).isEqualTo("Latte");
        assertThat(body.get("lines").get(0).get("quantity").asInt()).isEqualTo(2);
        assertThat(body.get("lines").get(0).has("unitPrice")).isFalse();
        // placing an order is one event: nothing else may follow it
        assertThat(rabbit.receive(spy.getName(), 1_000)).isNull();
    }

    @Test
    void cancelOrder_publishesOrderCancelled() {
        UUID orderId = placeLatteOrder(5);
        receive("order.placed");

        cancelOrder.execute(new CancelOrderCommand(orderId));

        JsonNode body = receive("order.cancelled");
        assertThat(body.get("orderId").asString()).isEqualTo(orderId.toString());
        assertThat(body.size()).isEqualTo(1);
    }

    // table 0 fails validation: no order, so the kitchen must hear nothing
    @Test
    void failedPlace_sendsNothing() {
        var result = placeOrder.execute(new PlaceOrderCommand(0, UUID.randomUUID(), "waiter01",
                List.of(new PlaceOrderCommand.Item(LATTE, 2))));

        assertThat(result.isFailure()).isTrue();
        assertThat(rabbit.receive(spy.getName(), 1_000)).isNull();
    }
}
