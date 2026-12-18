package com.portfolioproject.kitchenservice.application;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.application.commands.cancelticket.CancelTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.cancelticket.CancelTicketUseCase;
import com.portfolioproject.kitchenservice.application.commands.markticketready.MarkTicketReadyCommand;
import com.portfolioproject.kitchenservice.application.commands.markticketready.MarkTicketReadyUseCase;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketUseCase;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.errors.KitchenErrors;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Contract (new types the code must add), each use case with a constructor taking TicketRepository
// and each command a record with one UUID (the order id):
//   application/commands/cancelticket/CancelTicketUseCase        Result<Void> execute(CancelTicketCommand)
//   application/commands/startticket/StartTicketUseCase          Result<Void> execute(StartTicketCommand)
//   application/commands/markticketready/MarkTicketReadyUseCase  Result<Void> execute(MarkTicketReadyCommand)
// Unknown id -> KitchenErrors.TICKET_NOT_FOUND. The aggregate decides the transition;
// a failure returns its error and saves nothing. Success saves the same ticket once.
@ExtendWith(MockitoExtension.class)
class TicketStatusUseCasesTest {

    private static final UUID ORDER_ID = UUID.randomUUID();

    @Mock
    private TicketRepository tickets;

    private CancelTicketUseCase cancel;
    private StartTicketUseCase start;
    private MarkTicketReadyUseCase markReady;

    @BeforeEach
    void setUp() {
        cancel = new CancelTicketUseCase(tickets);
        start = new StartTicketUseCase(tickets);
        markReady = new MarkTicketReadyUseCase(tickets);
    }

    // a ticket as it comes from the database, already in the given status
    private void stored(TicketStatus status) {
        TicketAggregate ticket = TicketAggregate.reconstitute(ORDER_ID, 5, List.of(new TicketLine("Latte", 1)),
                Instant.parse("2026-12-18T14:00:00Z"), status);
        when(tickets.findByID(ORDER_ID)).thenReturn(Optional.of(ticket));
    }

    private TicketAggregate savedTicket() {
        ArgumentCaptor<TicketAggregate> saved = ArgumentCaptor.forClass(TicketAggregate.class);
        verify(tickets).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void cancelTicket_unknownId_returnsNotFound() {
        when(tickets.findByID(ORDER_ID)).thenReturn(Optional.empty());

        Result<Void> result = cancel.execute(new CancelTicketCommand(ORDER_ID));

        assertThat(result.getError()).isEqualTo(KitchenErrors.TICKET_NOT_FOUND);
        verify(tickets, never()).save(any());
    }

    @Test
    void cancelTicket_preparing_savesCancelled() {
        stored(TicketStatus.PREPARING);

        Result<Void> result = cancel.execute(new CancelTicketCommand(ORDER_ID));

        assertThat(result.isSuccess()).isTrue();
        assertThat(savedTicket().getStatus()).isEqualTo(TicketStatus.CANCELLED);
    }

    @Test
    void cancelTicket_ready_returnsInvalidTransition_savesNothing() {
        stored(TicketStatus.READY);

        Result<Void> result = cancel.execute(new CancelTicketCommand(ORDER_ID));

        assertThat(result.getError()).isEqualTo(KitchenErrors.INVALID_STATUS_TRANSITION);
        verify(tickets, never()).save(any());
    }

    @Test
    void startTicket_new_savesPreparing() {
        stored(TicketStatus.NEW);

        Result<Void> result = start.execute(new StartTicketCommand(ORDER_ID));

        assertThat(result.isSuccess()).isTrue();
        assertThat(savedTicket().getStatus()).isEqualTo(TicketStatus.PREPARING);
    }

    @Test
    void startTicket_unknownId_returnsNotFound() {
        when(tickets.findByID(ORDER_ID)).thenReturn(Optional.empty());

        Result<Void> result = start.execute(new StartTicketCommand(ORDER_ID));

        assertThat(result.getError()).isEqualTo(KitchenErrors.TICKET_NOT_FOUND);
        verify(tickets, never()).save(any());
    }

    @Test
    void markReady_preparing_savesReady() {
        stored(TicketStatus.PREPARING);

        Result<Void> result = markReady.execute(new MarkTicketReadyCommand(ORDER_ID));

        assertThat(result.isSuccess()).isTrue();
        assertThat(savedTicket().getStatus()).isEqualTo(TicketStatus.READY);
    }

    @Test
    void markReady_new_returnsInvalidTransition_savesNothing() {
        stored(TicketStatus.NEW);

        Result<Void> result = markReady.execute(new MarkTicketReadyCommand(ORDER_ID));

        assertThat(result.getError()).isEqualTo(KitchenErrors.INVALID_STATUS_TRANSITION);
        verify(tickets, never()).save(any());
    }
}
