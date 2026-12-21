package com.portfolioproject.kitchenservice.infrastructure.messaging;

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
    static final String KITCHEN_QUEUE = "coffeeshop.order-events";
    static final String KEY_PREPARING = "kitchen.preparing";
    static final String KEY_READY = "kitchen.ready";

    @Bean
    TopicExchange coffeeshopExchange()
    {
        return new TopicExchange(EXCHANGE);
    }
    @Bean
     Queue kitchenOrderEventsQueue()
    {
        return new Queue(KITCHEN_QUEUE);
    }
    @Bean
    Binding orderEventsBinding(Queue queue,TopicExchange exchange)
    {
        return BindingBuilder.bind(queue).to(exchange).with("order.*");
    }


    @Bean
    MessageConverter converter(JsonMapper mapper)
    {
        return new JacksonJsonMessageConverter(mapper);
    }

}
