package com.portfolioproject.kitchenservice.application;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.application.commands.createticket.CreateTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.createticket.CreateTicketUseCase;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Contract (new types the code must add):
//   application/commands/createticket/CreateTicketCommand: record (UUID orderId, int tableNo, List<TicketLine> lines)
//   application/commands/createticket/CreateTicketUseCase(TicketRepository, Clock)
//       Result<Void> execute(CreateTicketCommand)
// The ticket is received "now" by the given Clock. The same order arriving twice is not an error:
// success, nothing saved (ticket id = order id makes the second message a duplicate).
@ExtendWith(MockitoExtension.class)
class CreateTicketUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-18T14:00:00Z");
    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final List<TicketLine> LINES = List.of(new TicketLine("Latte", 2), new TicketLine("Cookie", 1));

    @Mock
    private TicketRepository tickets;

    private CreateTicketUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new CreateTicketUseCase(tickets, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createTicket_new_savesNewTicketWithClockTime() {
        when(tickets.exists(ORDER_ID)).thenReturn(false);

        Result<Void> result = useCase.execute(new CreateTicketCommand(ORDER_ID, 5, LINES));

        assertThat(result.isSuccess()).isTrue();
        ArgumentCaptor<TicketAggregate> saved = ArgumentCaptor.forClass(TicketAggregate.class);
        verify(tickets).save(saved.capture());
        TicketAggregate ticket = saved.getValue();
        assertThat(ticket.getOrderId()).isEqualTo(ORDER_ID);
        assertThat(ticket.getTableNo()).isEqualTo(5);
        assertThat(ticket.getLines()).containsExactlyElementsOf(LINES);
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.NEW);
        assertThat(ticket.getReceivedAt()).isEqualTo(NOW);
    }

    @Test
    void createTicket_existingId_doesNothing() {
        when(tickets.exists(ORDER_ID)).thenReturn(true);

        Result<Void> result = useCase.execute(new CreateTicketCommand(ORDER_ID, 5, LINES));

        assertThat(result.isSuccess()).isTrue();
        verify(tickets, never()).save(any());
    }
}
