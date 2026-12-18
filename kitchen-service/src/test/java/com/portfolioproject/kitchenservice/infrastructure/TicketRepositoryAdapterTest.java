package com.portfolioproject.kitchenservice.infrastructure;

import com.portfolioproject.kitchenservice.TestcontainersConfig;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.events.TicketPreparingEvent;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import com.portfolioproject.kitchenservice.infrastructure.adapters.TicketRepositoryAdapter;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Contract: TicketRepository
//   Optional<TicketAggregate> findByID(UUID orderId)
//   boolean exists(UUID orderId)
//   List<TicketAggregate> findOpen()     NEW or PREPARING, oldest receivedAt first
//   void save(TicketAggregate ticket)    insert if new, else update the status on the loaded entity;
//                                        then publish the ticket's domain events
// Real Postgres + Flyway schema + ddl-auto: validate. Every test rolls back, so each one starts with no tickets.
@DataJpaTest
@RecordApplicationEvents
@Import({TestcontainersConfig.class, TicketRepositoryAdapter.class})
class TicketRepositoryAdapterTest {

    private static final Instant TEN = Instant.parse("2026-12-13T10:00:00Z");
    private static final List<TicketLine> LINES = List.of(new TicketLine("Latte", 2), new TicketLine("Cookie", 1));

    @Autowired
    private TicketRepository repository;

    @Autowired
    private EntityManager em;

    @Autowired
    private ApplicationEvents events;

    // flush = write SQL now, clear = forget cached entities, so the next read really hits the database
    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private TicketAggregate saved(TicketStatus status, Instant receivedAt) {
        TicketAggregate ticket = TicketAggregate.reconstitute(UUID.randomUUID(), 5, LINES, receivedAt, status);
        repository.save(ticket);
        return ticket;
    }

    private long ticketRows() {
        return ((Number) em.createNativeQuery("select count(*) from kitchen_tickets").getSingleResult()).longValue();
    }

    // --- save + findByID + exists ---

    @Test
    void save_thenFindByID_returnsSameTicketWithLinesInOrder() {
        TicketAggregate ticket = saved(TicketStatus.NEW, TEN);
        flushAndClear();

        TicketAggregate found = repository.findByID(ticket.getOrderId()).orElseThrow();
        assertThat(found.getOrderId()).isEqualTo(ticket.getOrderId());
        assertThat(found.getTableNo()).isEqualTo(5);
        assertThat(found.getLines()).containsExactlyElementsOf(LINES);
        assertThat(found.getReceivedAt()).isEqualTo(TEN);
        assertThat(found.getStatus()).isEqualTo(TicketStatus.NEW);
        assertThat(found.getDomainEvents()).isEmpty();
    }

    @Test
    void findByID_unknown_isEmpty() {
        assertThat(repository.findByID(UUID.randomUUID())).isEmpty();
    }

    @Test
    void exists_isTrueOnlyForSavedTicket() {
        TicketAggregate ticket = saved(TicketStatus.NEW, TEN);
        flushAndClear();

        assertThat(repository.exists(ticket.getOrderId())).isTrue();
        assertThat(repository.exists(UUID.randomUUID())).isFalse();
    }

    // --- save an existing ticket (update) ---

    @Test
    void save_afterStart_updatesStatusInsteadOfInserting() {
        TicketAggregate ticket = saved(TicketStatus.NEW, TEN);
        flushAndClear();

        TicketAggregate loaded = repository.findByID(ticket.getOrderId()).orElseThrow();
        loaded.start();
        repository.save(loaded);
        flushAndClear();

        TicketAggregate found = repository.findByID(ticket.getOrderId()).orElseThrow();
        assertThat(found.getStatus()).isEqualTo(TicketStatus.PREPARING);
        assertThat(found.getLines()).containsExactlyElementsOf(LINES);
        assertThat(ticketRows()).isEqualTo(1);
    }

    // --- findOpen ---

    @Test
    void findOpen_returnsNewAndPreparingOldestFirst() {
        // saved out of order on purpose: the order must come from received_at, not from insertion
        TicketAggregate newest = saved(TicketStatus.NEW, TEN.plusSeconds(120));
        TicketAggregate oldest = saved(TicketStatus.PREPARING, TEN);
        TicketAggregate middle = saved(TicketStatus.NEW, TEN.plusSeconds(60));
        saved(TicketStatus.READY, TEN.plusSeconds(30));
        saved(TicketStatus.CANCELLED, TEN.plusSeconds(90));
        flushAndClear();

        assertThat(repository.findOpen()).extracting(TicketAggregate::getOrderId)
                .containsExactly(oldest.getOrderId(), middle.getOrderId(), newest.getOrderId());
    }

    // --- events ---

    @Test
    void save_publishesDomainEvents() {
        TicketAggregate ticket = TicketAggregate.create(UUID.randomUUID(), 5, LINES, TEN);
        ticket.start();

        repository.save(ticket);

        assertThat(events.stream(TicketPreparingEvent.class)).singleElement()
                .extracting(TicketPreparingEvent::getOrderId).isEqualTo(ticket.getOrderId());
    }
}
