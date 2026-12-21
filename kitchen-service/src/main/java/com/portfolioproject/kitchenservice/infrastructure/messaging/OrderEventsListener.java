package com.portfolioproject.kitchenservice.infrastructure.messaging;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.application.commands.cancelticket.CancelTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.cancelticket.CancelTicketUseCase;
import com.portfolioproject.kitchenservice.application.commands.createticket.CreateTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.createticket.CreateTicketUseCase;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.infrastructure.messaging.messages.OrderCancelledMessage;
import com.portfolioproject.kitchenservice.infrastructure.messaging.messages.OrderPlacedMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@Component
public class OrderEventsListener
{
    private final CreateTicketUseCase createTicketUseCase;
    private final CancelTicketUseCase cancelTicketUseCase;
    private final JsonMapper jsonMapper;
    private static final Logger log = LoggerFactory.getLogger(OrderEventsListener.class);
    public OrderEventsListener(CreateTicketUseCase createTicketUseCase, CancelTicketUseCase cancelTicketUseCase, JsonMapper jsonMapper) {
        this.createTicketUseCase = createTicketUseCase;
        this.cancelTicketUseCase = cancelTicketUseCase;
        this.jsonMapper = jsonMapper;
    }
    @RabbitListener(queues = MessagingConfig.KITCHEN_QUEUE)
    public void onMessage(Message msg)
    {
        String  key = msg.getMessageProperties().getReceivedRoutingKey();
        switch (key)
        {
            case "order.placed" -> handlePlaced(msg);
            case "order.cancelled" -> handleCancelled(msg);
            default -> log.warn("Unknown routing key {}", key);
        }
    }

    // bad JSON is not caught on purpose (the message converter rejects it even before this method): requeue is off, so it is dropped
    private void handlePlaced(Message ms)
    {
        OrderPlacedMessage placedMsg = jsonMapper.readValue(ms.getBody(), OrderPlacedMessage.class);
        List<TicketLine> lines = placedMsg.lines().stream()
                .map(line -> new TicketLine(line.name(), line.quantity()))
                .toList();
        createTicketUseCase.execute(new CreateTicketCommand(placedMsg.orderId(), placedMsg.tableNo(), lines));
    }

    private void handleCancelled(Message ms)
    {
        OrderCancelledMessage cancelledMsg = jsonMapper.readValue(ms.getBody(), OrderCancelledMessage.class);
        var  cancelCmd = new CancelTicketCommand(cancelledMsg.orderId());
        Result<Void> result = cancelTicketUseCase.execute(cancelCmd);
        if (result.isFailure()) log.warn("Cancel skipped for order {}: {}", cancelledMsg.orderId(), result.getError().code());

    }
}
