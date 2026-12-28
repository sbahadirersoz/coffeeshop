package com.portfolioproject.kitchenservice.infrastructure.messaging;

import com.portfolioproject.kitchenservice.domain.events.TicketPreparingEvent;
import com.portfolioproject.kitchenservice.domain.events.TicketReadyEvent;
import com.portfolioproject.kitchenservice.infrastructure.messaging.messages.OrderPreparingMessage;
import com.portfolioproject.kitchenservice.infrastructure.messaging.messages.OrderReadyMessage;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class TicketEventsPublisher {
    private final RabbitTemplate template;

    public TicketEventsPublisher(RabbitTemplate template) {
        this.template = template;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPreparing(TicketPreparingEvent event)
    {
        var eventToMessage = new OrderPreparingMessage(event.getOrderId());
        template.convertAndSend(MessagingConfig.EXCHANGE,MessagingConfig.KEY_PREPARING ,eventToMessage);
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReady(TicketReadyEvent event)
    {
        var eventToMessage = new OrderReadyMessage(event.getOrderId());
        template.convertAndSend(MessagingConfig.EXCHANGE,MessagingConfig.KEY_READY,eventToMessage);
    }
}
