package com.portfolioproject.kitchenservice.infrastructure.messaging;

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
    static final String KITCHEN_QUEUE = "kitchen.order-events";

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
