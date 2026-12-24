package com.portfolioproject.orderservice.infrastructure.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class MessagingConfig
{

    static final String EXCHANGE = "coffeeshop.events";
    static final String ORDER_QUEUE = "order.kitchen-events";

    static final String KEY_PLACED = "order.placed";
    static final String KEY_CANCELLED = "order.cancelled";
    @Bean
    TopicExchange coffeeshopExchange()
    {
        return new TopicExchange(EXCHANGE);
    }
    @Bean
    Queue kitchenOrderEventsQueue()
    {
        return new Queue(ORDER_QUEUE);
    }
    @Bean
    Binding orderEventsBinding(Queue queue, TopicExchange exchange)
    {
        return BindingBuilder.bind(queue).to(exchange).with("kitchen.*");
    }


    @Bean
    MessageConverter converter(JsonMapper mapper)
    {
        return new JacksonJsonMessageConverter(mapper);
    }


}
