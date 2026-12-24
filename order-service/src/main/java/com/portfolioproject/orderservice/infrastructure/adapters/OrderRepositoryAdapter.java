package com.portfolioproject.orderservice.infrastructure.adapters;

import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.repositories.OrderRepository;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import com.portfolioproject.orderservice.infrastructure.mapper.OrderMapper;
import com.portfolioproject.orderservice.infrastructure.repositories.SpringDataOrderRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class OrderRepositoryAdapter implements OrderRepository {

    private final SpringDataOrderRepository repository;
    private final OrderMapper mapper;
    private final ApplicationEventPublisher publisher;

    public OrderRepositoryAdapter(SpringDataOrderRepository repository, OrderMapper mapper, ApplicationEventPublisher publisher) {
        this.repository = repository;
        this.mapper = mapper;
        this.publisher = publisher;
    }


    @Override
    public Optional<OrderAggregate> findByID(OrderID id) {
        return repository.findById(id.getOrderID()).map(mapper::toDomain);
    }


    @Override
    public List<OrderAggregate> findOpenOrdersByTable(int tableNo) {
        return repository.findByTableNoAndStatusIn(tableNo, OrderStatus.OPEN)
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<OrderAggregate> findByWaiterID(UUID waiterID) {
        return repository.findOrderEntityByWaiterId(waiterID).stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<OrderAggregate> findByOrderStatus(OrderStatus status) {
        return repository.findOrderEntityByStatus(status).stream().map(mapper::toDomain).toList();
    }

    @Override
    @Transactional
    public void save(OrderAggregate aggregate) {
        repository.findById(aggregate.getId().getOrderID()).ifPresentOrElse(
                entity -> entity.updateStatus(aggregate.getStatus()),
                () -> repository.save(mapper.toEntity(aggregate)));
        aggregate.getDomainEvents().forEach(publisher::publishEvent);
    }
}
