package com.portfolioproject.kitchenservice.application;

import com.portfolioproject.kitchenservice.application.queries.opentickets.OpenTicketResponse;
import com.portfolioproject.kitchenservice.application.queries.opentickets.OpenTicketsQueryUseCase;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

// Contract (new types the code must add):
//   application/queries/opentickets/OpenTicketResponse:
//       record (UUID orderId, int tableNo, TicketStatus status, List<TicketLine> lines, Instant receivedAt)
//   application/queries/opentickets/OpenTicketsQueryUseCase(TicketRepository)
//       List<OpenTicketResponse> execute()
// The repository already filters and sorts (findOpen); the query only maps and keeps the order.
@ExtendWith(MockitoExtension.class)
class OpenTicketsQueryUseCaseTest {

    @Mock
    private TicketRepository tickets;

    @Test
    void openTickets_mapsRepositoryResultInOrder() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        Instant ten = Instant.parse("2026-12-18T10:00:00Z");
        Instant eleven = Instant.parse("2026-12-18T11:00:00Z");
        List<TicketLine> latte = List.of(new TicketLine("Latte", 2));
        List<TicketLine> tea = List.of(new TicketLine("Tea", 1));
        when(tickets.findOpen()).thenReturn(List.of(
                TicketAggregate.reconstitute(first, 3, latte, ten, TicketStatus.PREPARING),
                TicketAggregate.reconstitute(second, 7, tea, eleven, TicketStatus.NEW)));

        List<OpenTicketResponse> result = new OpenTicketsQueryUseCase(tickets).execute();

        assertThat(result).containsExactly(
                new OpenTicketResponse(first, 3, TicketStatus.PREPARING, latte, ten),
                new OpenTicketResponse(second, 7, TicketStatus.NEW, tea, eleven));
    }
}
