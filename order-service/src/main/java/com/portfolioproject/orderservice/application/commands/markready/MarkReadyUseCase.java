package com.portfolioproject.orderservice.application.commands.markready;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.domain.repositories.OrderRepository;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.failure;
import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.success;

@Service
public class MarkReadyUseCase {
    private final OrderRepository repository;

    public MarkReadyUseCase(OrderRepository repository) {
        this.repository = repository;
    }
    @Transactional
    public Result<Void>execute(UUID  orderId)
    {
        var id  = OrderID.createFromUUID(orderId);
        Optional<OrderAggregate> byID = repository.findByID(id);
        if (byID.isEmpty()) return failure(OrderErrors.ORDER_NOT_FOUND);
        Result<Void> orderReadyResult = byID.get().markReady();
        if (orderReadyResult.isFailure()) return failure(orderReadyResult.getError());
        repository.save(byID.get());
        return success();
    }
}
