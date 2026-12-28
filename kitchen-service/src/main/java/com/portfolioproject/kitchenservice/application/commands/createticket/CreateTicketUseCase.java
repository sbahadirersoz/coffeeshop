package com.portfolioproject.kitchenservice.application.commands.createticket;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.success;

@Service
public class CreateTicketUseCase {
    private final TicketRepository repository;
    private final Clock clock;

    public CreateTicketUseCase(TicketRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public Result<Void> execute(CreateTicketCommand cmd) {
        if (repository.exists(cmd.orderId())) return success();
        var ticketAggregate = TicketAggregate.create(cmd.orderId(), cmd.tableNo(), cmd.lines(), clock.instant());

        repository.save(ticketAggregate);
        return success();
    }
}
