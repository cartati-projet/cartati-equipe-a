package com.bankati.acquirer.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
public class Messaging {

    public static final String EXCHANGE = "cartati.events";
    public static final String ROUTING_KEY = "payment.status-changed";
    public static final String QUEUE = "merchant.payment-status-changed";

    @Bean
    TopicExchange events() {
        return new TopicExchange(EXCHANGE);
    }

    /** La file est aussi déclarée ici : rien n'est perdu si merchant-service n'a pas encore démarré. */
    @Bean
    Queue statusQueue() {
        return new Queue(QUEUE, true);
    }

    @Bean
    Binding statusBinding(Queue statusQueue, TopicExchange events) {
        return BindingBuilder.bind(statusQueue).to(events).with(ROUTING_KEY);
    }

    @Bean
    MessageConverter jsonConverter(ObjectMapper mapper) {
        return new Jackson2JsonMessageConverter(mapper);
    }
}
