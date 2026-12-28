package com.portfolioproject.kitchenservice.infrastructure.adapters;

import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;
import com.portfolioproject.kitchenservice.domain.repositories.TicketRepository;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import com.portfolioproject.kitchenservice.infrastructure.entity.TicketEntity;
import com.portfolioproject.kitchenservice.infrastructure.repositories.SpringDataTicketRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TicketRepositoryAdapter implements TicketRepository
{
    private final SpringDataTicketRepository repository;
    private final ApplicationEventPublisher  publisher;

    public TicketRepositoryAdapter(SpringDataTicketRepository repository, ApplicationEventPublisher publisher) {
        this.repository = repository;
        this.publisher = publisher;
    }



    @Override
    public Optional<TicketAggregate> findByID(UUID orderId) {
        return repository.findById(orderId).map(TicketEntity::toDomain);
    }

    @Override
    public boolean exists(UUID orderId) {
        return repository.existsById(orderId);
    }

    @Override
    public List<TicketAggregate> findOpen() {
        return repository.findByStatusInOrderByReceivedAtAsc(List.of(TicketStatus.NEW,TicketStatus.PREPARING))
                .stream().map(TicketEntity::toDomain).toList();
    }

    @Override
    @Transactional
    public void save(TicketAggregate aggregate)
    {
        repository.findById(aggregate.getOrderId())
                .ifPresentOrElse(entity -> entity.updateStatus(aggregate.getStatus())
                        ,()->repository.save(TicketEntity.fromAgg(aggregate)));
         aggregate.getDomainEvents().forEach(publisher::publishEvent);
    }
}
