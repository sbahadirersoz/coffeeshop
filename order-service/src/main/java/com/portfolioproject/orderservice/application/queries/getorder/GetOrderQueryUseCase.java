package com.portfolioproject.orderservice.application.queries.getorder;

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
public class GetOrderQueryUseCase {
    private final OrderRepository repository;

    public GetOrderQueryUseCase(OrderRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Result<GetOrderQueryResponse> execute(GetOrderQuery query)
    {
        var id  = OrderID.createFromUUID(query.orderId());
        Optional<OrderAggregate> byID = repository.findByID(id);
        return
                byID.map(aggregate -> success(GetOrderQueryResponse.fromAgg(aggregate))).orElseGet(() -> failure(OrderErrors.ORDER_NOT_FOUND));
    }
}
