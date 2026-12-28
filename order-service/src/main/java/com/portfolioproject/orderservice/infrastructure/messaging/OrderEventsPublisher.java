package com.portfolioproject.orderservice.infrastructure.messaging;

import com.portfolioproject.orderservice.domain.events.OrderCancelledEvent;
import com.portfolioproject.orderservice.domain.events.OrderPlacedEvent;
import com.portfolioproject.orderservice.infrastructure.messaging.messages.OrderCancelledMessage;
import com.portfolioproject.orderservice.infrastructure.messaging.messages.OrderPlacedMessage;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Component
public class OrderEventsPublisher
{
    private final RabbitTemplate template;

    public OrderEventsPublisher(RabbitTemplate template) {
        this.template = template;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPlaced(OrderPlacedEvent event)
    {
        List<OrderPlacedMessage.Line> list = event.getLines().stream().map(x -> new OrderPlacedMessage.Line(x.name(), x.quantity())).toList();
        OrderPlacedMessage message = new OrderPlacedMessage(event.getOrderID().getOrderID(), event.getTableNo(), list);
        template.convertAndSend(MessagingConfig.EXCHANGE,MessagingConfig.KEY_PLACED,message);
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCancelled(OrderCancelledEvent event)
    {
        OrderCancelledMessage message = new OrderCancelledMessage(event.getOrderID().getOrderID());
        template.convertAndSend(MessagingConfig.EXCHANGE,MessagingConfig.KEY_CANCELLED,message);
    }
}
