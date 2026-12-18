package com.portfolioproject.kitchenservice.application.commands.cancelticket;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.errors.KitchenErrors;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class CancelTicketUseCase {
    private final TicketRepository repo;

    public CancelTicketUseCase(TicketRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public Result<Void> execute(CancelTicketCommand cmd) {
        Optional<TicketAggregate> byID = repo.findByID(cmd.id());
        if (byID.isEmpty()) return Result.failure(KitchenErrors.TICKET_NOT_FOUND);
        Result<Void> cancelResult = byID.get().cancel();
        if (cancelResult.isFailure()) return cancelResult;
        repo.save(byID.get());
        return cancelResult;
    }

}
