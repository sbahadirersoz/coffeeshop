package com.portfolioproject.orderservice.infrastructure.mapper;

import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.infrastructure.entity.OrderEntity;
import com.portfolioproject.orderservice.infrastructure.entity.OrderLineEmbeddable;
import org.springframework.stereotype.Component;

@Component
public class OrderMapper
{
    public OrderAggregate toDomain(OrderEntity entity)
    {
            return OrderAggregate.reconstitute(
                    OrderID.createFromUUID(entity.getId()),
                    entity.getTableNo(),
                    entity.getWaiterId(),
                    entity.getWaiterUsername(),
                    entity.getStatus(),
                    entity.getLines().stream().map(OrderLineEmbeddable::toDomain).toList());
        }
    public OrderEntity toEntity(OrderAggregate  aggregate)
    {
        return OrderEntity.fromAggregate(aggregate);
    }

}
