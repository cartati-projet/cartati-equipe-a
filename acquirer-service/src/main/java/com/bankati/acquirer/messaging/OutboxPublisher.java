package com.bankati.acquirer.messaging;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.bankati.acquirer.domain.OutboxEvent;
import com.bankati.acquirer.dto.PaymentEvent;
import com.bankati.acquirer.repository.OutboxRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Publie au moins une fois : merchant-service dédoublonne. RabbitMQ en panne = les lignes attendent dans outbox. */
@Component
@ConditionalOnProperty(name = "acquirer.publisher.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository outbox;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    private final Clock clock;

    public OutboxPublisher(OutboxRepository outbox, RabbitTemplate rabbit, ObjectMapper mapper, Clock clock) {
        this.outbox = outbox;
        this.rabbit = rabbit;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${acquirer.publisher.interval-ms:2000}")
    public void publish() {
        for (OutboxEvent row : outbox.findTop100ByPublishedAtIsNullOrderById()) {
            try {
                PaymentEvent event = mapper.readValue(row.getPayload(), PaymentEvent.class);
                rabbit.invoke(channel -> {
                    channel.convertAndSend(Messaging.EXCHANGE, Messaging.ROUTING_KEY, event);
                    channel.waitForConfirmsOrDie(5000);
                    return null;
                });
            } catch (AmqpException e) {
                log.warn("RabbitMQ indisponible, nouvel essai plus tard : {}", e.getClass().getSimpleName());
                return;
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                log.error("Événement illisible dans la table outbox (id={})", row.getId());
                continue;
            }
            row.published(clock.instant());
            outbox.save(row);
        }
    }
}
