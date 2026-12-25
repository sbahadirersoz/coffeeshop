package com.portfolioproject.orderservice.infrastructure.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.ClassMapper;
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
    Queue orderKitchenEventsQueue()
    {
        return new Queue(ORDER_QUEUE);
    }
    @Bean
    Binding kitchenEventsBinding(Queue queue,TopicExchange exchange)
    {
        return BindingBuilder.bind(queue).to(exchange).with("kitchen.*");
    }
    @Bean
    MessageConverter converter(JsonMapper mapper)
    {
        var converter = new JacksonJsonMessageConverter(mapper);
        converter.setClassMapper(new ClassMapper() {
            @Override
            public void fromClass(Class<?> clazz, MessageProperties props) { } // the JSON is the contract: send no Java class name
            @Override
            public Class<?> toClass(MessageProperties props) { return Object.class; } // listeners read the raw body themselves
        });
        return converter;
    }

}
