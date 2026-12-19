package com.portfolioproject.kitchenservice.infrastructure.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MessagingConfig
{
    @Bean
    TopicExchange coffeeshopExchange()
    {
        return new TopicExchange("coffeeshop.events");
    }
    @Bean
     Queue kitchenOrderEventsQueue()
    {
        return new Queue("kitchen.order-events");
    }
    @Bean
    Binding orderEventsBinding(Queue queue,TopicExchange exchange)
    {
        return BindingBuilder.bind(queue).to(exchange).with("order.*");
    }


}
