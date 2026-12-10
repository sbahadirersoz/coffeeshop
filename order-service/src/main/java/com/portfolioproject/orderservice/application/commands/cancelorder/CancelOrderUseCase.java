package com.portfolioproject.orderservice.application.commands.cancelorder;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.domain.repositories.OrderRepository;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.failure;
import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.success;

@Service
public class CancelOrderUseCase {
    private final OrderRepository repository;

    public CancelOrderUseCase(OrderRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Result<Void> execute(CancelOrderCommand cmd) {
        var id = OrderID.createFromUUID(cmd.orderId());
        Optional<OrderAggregate> byID = repository.findByID(id);
        if (byID.isEmpty()) return failure(OrderErrors.ORDER_NOT_FOUND);
        Result<Void> orderCancelResult = byID.get().cancel();
        if (orderCancelResult.isFailure()) return failure(orderCancelResult.getError());
        repository.save(byID.get());
        return success();
    }
}
