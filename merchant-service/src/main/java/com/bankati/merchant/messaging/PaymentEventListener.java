package com.bankati.merchant.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.bankati.merchant.domain.PaymentEvent;
import com.bankati.merchant.service.TransactionProjection;

@Component
public class PaymentEventListener {

    private final TransactionProjection projection;

    public PaymentEventListener(TransactionProjection projection) {
        this.projection = projection;
    }

    @RabbitListener(queues = Messaging.QUEUE)
    public void onStatusChanged(PaymentEvent event) {
        projection.apply(event);
    }
}
