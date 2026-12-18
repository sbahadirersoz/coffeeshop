package com.portfolioproject.kitchenservice.application.queries.opentickets;

import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OpenTicketsQueryUseCase {
    private final TicketRepository repository;

    public OpenTicketsQueryUseCase(TicketRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<OpenTicketResponse> execute() {
        List<TicketAggregate> open = repository.findOpen();
        List<OpenTicketResponse> list = open.stream().map(OpenTicketResponse::fromAgg).toList();
        return list;
    }
}
