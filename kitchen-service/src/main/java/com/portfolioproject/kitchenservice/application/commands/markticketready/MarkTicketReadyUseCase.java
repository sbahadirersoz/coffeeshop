package com.portfolioproject.kitchenservice.application.commands.markticketready;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.errors.KitchenErrors;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class MarkTicketReadyUseCase
{
    private final TicketRepository repository;

    public MarkTicketReadyUseCase(TicketRepository repository) {
        this.repository = repository;
    }
    @Transactional
    public Result<Void> execute(MarkTicketReadyCommand   cmd )
    {
        Optional<TicketAggregate> byID = repository.findByID(cmd.id());
        if (byID.isEmpty()) return Result.failure(KitchenErrors.TICKET_NOT_FOUND);
        Result<Void> voidResult = byID.get().markReady();
        if (voidResult.isSuccess()) {  repository.save(byID.get());}
        return voidResult;
    }
}
