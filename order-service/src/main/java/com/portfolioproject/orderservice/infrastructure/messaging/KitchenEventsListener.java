package com.portfolioproject.orderservice.infrastructure.messaging;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.application.commands.markready.MarkReadyUseCase;
import com.portfolioproject.orderservice.application.commands.startpreparing.StartPreparingUseCase;
import com.portfolioproject.orderservice.infrastructure.messaging.messages.OrderPreparingMessage;
import com.portfolioproject.orderservice.infrastructure.messaging.messages.OrderReadyMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class KitchenEventsListener {
    private static final Logger log = LoggerFactory.getLogger(KitchenEventsListener.class);
    private final MarkReadyUseCase markReadyUseCase;
    private final StartPreparingUseCase startPreparingUseCase;
    private final JsonMapper mapper;


    public KitchenEventsListener(MarkReadyUseCase markReadyUseCase, StartPreparingUseCase startPreparingUseCase, JsonMapper mapper) {
        this.markReadyUseCase = markReadyUseCase;
        this.startPreparingUseCase = startPreparingUseCase;
        this.mapper = mapper;
    }

    @RabbitListener(queues = MessagingConfig.ORDER_QUEUE)
    public void onMessage(Message msg) {
        String key = msg.getMessageProperties().getReceivedRoutingKey();
        switch (key) {
            case "kitchen.ready" -> handleReady(msg);
            case "kitchen.preparing" -> handlePreparing(msg);

            default -> log.warn("Unknown routing key {}", key);

        }
    }


    private void handlePreparing(Message msg) {
        OrderPreparingMessage orderPreparingMessage = mapper.readValue(msg.getBody(), OrderPreparingMessage.class);
        Result<Void> execute = startPreparingUseCase.execute(orderPreparingMessage.orderId());
        if (execute.isFailure())
            log.warn("Preparing skipped for order {}: {}", orderPreparingMessage.orderId(), execute.getError().code());

    }

    private void handleReady(Message msg) {
        OrderReadyMessage orderReadyMessage = mapper.readValue(msg.getBody(), OrderReadyMessage.class);
        Result<Void> execute = markReadyUseCase.execute(orderReadyMessage.orderId());
        if (execute.isFailure())
            log.warn("Ready skipped for order {}: {}", orderReadyMessage.orderId(), execute.getError().code());

    }

}
