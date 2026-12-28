package com.portfolioproject.orderservice.application.commands.startpreparing;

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
public class StartPreparingUseCase {
    private final OrderRepository repository;

    public StartPreparingUseCase(OrderRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Result<Void> execute(UUID orderId) {
        var id = OrderID.createFromUUID(orderId);
        Optional<OrderAggregate> byID = repository.findByID(id);
        if (byID.isEmpty()) return failure(OrderErrors.ORDER_NOT_FOUND);
        Result<Void> startPreparingResult = byID.get().startPreparing();
        if (startPreparingResult.isFailure()) return failure(startPreparingResult.getError());
        repository.save(byID.get());
        return success();
    }
}
