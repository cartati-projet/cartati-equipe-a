package com.bankati.acquirer.support;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.bankati.acquirer.domain.Channel;
import com.bankati.acquirer.dto.CardInput;
import com.bankati.acquirer.dto.CreatePaymentRequest;
import com.bankati.acquirer.repository.OutboxRepository;
import com.bankati.acquirer.repository.PaymentRepository;
import com.bankati.acquirer.repository.RefundRepository;
import com.bankati.acquirer.service.PaymentService;
import com.bankati.acquirer.service.RetryJob;

/** Base des tests d'intégration : vraie base (H2 en mode PostgreSQL, mêmes migrations Flyway), faux switch. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestBeans.class)
public abstract class AcquirerIT {

    protected static final CardInput CARD = new CardInput("4000001234567893", 12, 2029, "123");

    @Autowired protected PaymentService service;
    @Autowired protected PaymentRepository payments;
    @Autowired protected RefundRepository refunds;
    @Autowired protected OutboxRepository outbox;
    @Autowired protected TestBeans.FakeSwitch network;
    @Autowired protected TestClock clock;
    @Autowired(required = false) protected RetryJob retryJob;

    @BeforeEach
    void reset() {
        network.reset();
        clock.set(TestBeans.BASE_TIME);
    }

    protected UUID newMerchant() {
        return UUID.randomUUID();
    }

    protected CreatePaymentRequest walletRequest(long amountCents, String token) {
        return new CreatePaymentRequest(amountCents, "MAD", Channel.WALLET, null, token, true);
    }

    protected CreatePaymentRequest request(long amountCents, boolean autoCapture) {
        return new CreatePaymentRequest(amountCents, "MAD", Channel.ONLINE, CARD, null, autoCapture);
    }
}
