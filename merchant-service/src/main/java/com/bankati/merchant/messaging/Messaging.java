package com.bankati.merchant.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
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

    /** Déclarée des deux côtés : rien n'est perdu si l'acquéreur démarre avant nous (ou l'inverse). */
    @Bean
    Queue statusQueue() {
        return new Queue(QUEUE, true);
    }

    @Bean
    Binding statusBinding(Queue statusQueue, TopicExchange events) {
        return BindingBuilder.bind(statusQueue).to(events).with(ROUTING_KEY);
    }

    /**
     * Le message vient d'un autre service : on lit le JSON selon NOTRE classe (le paramètre de la méthode d'écoute),
     * sans faire confiance au nom de classe écrit par l'expéditeur dans l'en-tête.
     */
    @Bean
    MessageConverter jsonConverter(ObjectMapper mapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(mapper);
        DefaultJackson2JavaTypeMapper types = new DefaultJackson2JavaTypeMapper();
        types.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(types);
        return converter;
    }
}
