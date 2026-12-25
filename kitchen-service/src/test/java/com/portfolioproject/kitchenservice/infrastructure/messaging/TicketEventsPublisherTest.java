package com.portfolioproject.kitchenservice.infrastructure.messaging;

import com.portfolioproject.kitchenservice.TestcontainersConfig;
import com.portfolioproject.kitchenservice.application.commands.markticketready.MarkTicketReadyCommand;
import com.portfolioproject.kitchenservice.application.commands.markticketready.MarkTicketReadyUseCase;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketUseCase;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Contract (kitchen-service -> order-service):
//   infrastructure/messaging/TicketEventsPublisher listens to the ticket's domain events with
//   @TransactionalEventListener(phase = AFTER_COMMIT) and sends to exchange "coffeeshop.events":
//     TicketPreparingEvent -> routing key "kitchen.preparing", body {"orderId":"..."}
//     TicketReadyEvent     -> routing key "kitchen.ready",     body {"orderId":"..."}
//   messages/OrderPreparingMessage and messages/OrderReadyMessage: record (UUID orderId)
//   JSON comes from a JacksonJsonMessageConverter bean in MessagingConfig
// Not @Transactional: a test transaction rolls back, so AFTER_COMMIT would never fire.
@SpringBootTest
@Import(TestcontainersConfig.class)
class TicketEventsPublisherTest {

    private static final long WAIT_MS = 5_000;

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private AmqpAdmin admin;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private StartTicketUseCase startTicket;

    @Autowired
    private MarkTicketReadyUseCase markReady;

    @Autowired
    private PlatformTransactionManager txManager;

    // stands in for order-service's queue: sees everything the kitchen publishes
    private Queue spy;

    @BeforeEach
    void declareSpyQueue() {
        // durable because RabbitMQ 4 refuses transient shared queues; deleted after each test
        spy = new Queue("test." + UUID.randomUUID(), true);
        admin.declareQueue(spy);
        admin.declareBinding(BindingBuilder.bind(spy).to(new TopicExchange("coffeeshop.events")).with("kitchen.*"));
    }

    @AfterEach
    void deleteSpyQueue() {
        admin.deleteQueue(spy.getName());
    }

    private UUID storedTicket(TicketStatus status) {
        UUID orderId = UUID.randomUUID();
        tickets.save(TicketAggregate.reconstitute(orderId, 5, List.of(new TicketLine("Latte", 1)), Instant.now(), status));
        return orderId;
    }

    private void assertPublished(String routingKey, UUID orderId) {
        Message message = rabbit.receive(spy.getName(), WAIT_MS);
        assertThat(message).as("message on %s", routingKey).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(routingKey);
        assertThat(message.getMessageProperties().getContentType()).isEqualTo("application/json");
        // the JSON is the contract: our Java class name must not travel (the order service cannot load it)
        assertThat(message.getMessageProperties().getHeaders()).doesNotContainKey("__TypeId__");
        assertThat(new String(message.getBody(), StandardCharsets.UTF_8))
                .isEqualTo("{\"orderId\":\"%s\"}".formatted(orderId));
    }

    @Test
    void startTicket_publishesKitchenPreparing() {
        UUID orderId = storedTicket(TicketStatus.NEW);

        startTicket.execute(new StartTicketCommand(orderId));

        assertPublished("kitchen.preparing", orderId);
    }

    @Test
    void markReady_publishesKitchenReady() {
        UUID orderId = storedTicket(TicketStatus.PREPARING);

        markReady.execute(new MarkTicketReadyCommand(orderId));

        assertPublished("kitchen.ready", orderId);
    }

    // the kitchen must not announce a change that never reached the database
    @Test
    void rolledBackStart_publishesNothing() {
        UUID orderId = storedTicket(TicketStatus.NEW);

        new TransactionTemplate(txManager).executeWithoutResult(tx -> {
            startTicket.execute(new StartTicketCommand(orderId));
            tx.setRollbackOnly();
        });

        assertThat(rabbit.receive(spy.getName(), 1_000)).isNull();
    }
}
