package com.portfolioproject.kitchenservice.infrastructure.messaging;

import com.portfolioproject.kitchenservice.TestcontainersConfig;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketUseCase;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

// Contract (order-service -> kitchen-service, see Global Constraints in the plan):
//   kitchen declares topic exchange "coffeeshop.events" and durable queue "kitchen.order-events" bound to "order.*"
//   one @RabbitListener on that queue, parameter org.springframework.amqp.core.Message,
//   switch on the received routing key:
//     order.placed    {"orderId","tableNo","lines":[{"name","quantity"}]}  -> CreateTicketUseCase
//     order.cancelled {"orderId"}                                        -> CancelTicketUseCase
//   body read with Spring's JsonMapper into records under infrastructure/messaging/messages
// Messages are sent here as raw JSON bytes with no type header, the way order-service will send them,
// so the test checks the JSON contract, not shared Java classes.
// Not @Transactional: the listener runs on its own thread and must see committed data.
@SpringBootTest
@Import(TestcontainersConfig.class)
class OrderEventsListenerTest {

    private static final String EXCHANGE = "coffeeshop.events";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private StartTicketUseCase startTicket;

    private void send(String routingKey, String json) {
        rabbit.send(EXCHANGE, routingKey, MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json")
                .build());
    }

    private static String placedJson(UUID orderId) {
        return """
                {"orderId":"%s","tableNo":5,"lines":[{"name":"Latte","quantity":2},{"name":"Cookie","quantity":1}]}
                """.formatted(orderId);
    }

    private void placeAndWait(UUID orderId) {
        send("order.placed", placedJson(orderId));
        await().atMost(TIMEOUT).until(() -> tickets.exists(orderId));
    }

    private TicketStatus statusOf(UUID orderId) {
        return tickets.findByID(orderId).map(TicketAggregate::getStatus).orElseThrow();
    }

    @Test
    void orderPlaced_createsTicket() {
        UUID orderId = UUID.randomUUID();

        placeAndWait(orderId);

        TicketAggregate ticket = tickets.findByID(orderId).orElseThrow();
        assertThat(ticket.getTableNo()).isEqualTo(5);
        assertThat(ticket.getLines()).containsExactly(new TicketLine("Latte", 2), new TicketLine("Cookie", 1));
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.NEW);
    }

    // A careless create would save a fresh NEW ticket over the existing one and lose the kitchen's progress.
    // The queue is handled one message at a time, so once the marker order exists the duplicate was handled too.
    @Test
    void orderPlacedAgain_afterStart_keepsTicketPreparing() {
        UUID orderId = UUID.randomUUID();
        placeAndWait(orderId);
        assertThat(startTicket.execute(new StartTicketCommand(orderId)).isSuccess()).isTrue();

        send("order.placed", placedJson(orderId));
        placeAndWait(UUID.randomUUID());

        assertThat(statusOf(orderId)).isEqualTo(TicketStatus.PREPARING);
    }

    @Test
    void orderCancelled_cancelsTicket() {
        UUID orderId = UUID.randomUUID();
        placeAndWait(orderId);

        send("order.cancelled", """
                {"orderId":"%s"}
                """.formatted(orderId));

        await().atMost(TIMEOUT).until(() -> statusOf(orderId) == TicketStatus.CANCELLED);
    }

    // default-requeue-rejected: false drops the bad message instead of retrying it forever
    @Test
    void badJson_isDropped_nextMessageStillHandled() {
        send("order.placed", "{not json");

        placeAndWait(UUID.randomUUID());
    }
}
