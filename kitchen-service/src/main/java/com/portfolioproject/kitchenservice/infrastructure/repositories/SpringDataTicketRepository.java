package com.portfolioproject.kitchenservice.infrastructure.repositories;

import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import com.portfolioproject.kitchenservice.infrastructure.entity.TicketEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SpringDataTicketRepository extends JpaRepository<TicketEntity, UUID>
{
     List<TicketEntity> findByStatusInOrderByReceivedAtAsc(Collection<TicketStatus> statuses);
}
