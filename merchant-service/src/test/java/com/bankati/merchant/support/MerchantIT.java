package com.bankati.merchant.support;

import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;

import com.bankati.merchant.client.AcquirerClient;
import com.bankati.merchant.domain.PaymentEvent;
import com.bankati.merchant.service.TransactionProjection;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
@Import(MerchantIT.Fakes.class)
public abstract class MerchantIT {

    @Autowired protected TransactionProjection projection;
    @Autowired protected Fakes.FakeAcquirer acquirer;

    protected static PaymentEvent event(UUID tx, UUID merchant, String status, long amount, long refunded, long revision,
                                        Instant createdAt) {
        return new PaymentEvent(tx, merchant, status, null, amount, refunded, "MAD", "ONLINE", "400000******7893",
                revision, createdAt, createdAt.plusSeconds(revision));
    }

    @TestConfiguration
    public static class Fakes {

        @Bean
        @Primary
        public FakeAcquirer fakeAcquirer() {
            return new FakeAcquirer();
        }

        public static class FakeAcquirer implements AcquirerClient {
            private static final ObjectMapper MAPPER = new ObjectMapper();
            public volatile UUID lastMerchant;
            public volatile UUID lastRefundId;
            public volatile long lastAmount;
            public volatile String lastCall;

            @Override
            public JsonNode cancel(UUID merchantId, UUID id) {
                lastMerchant = merchantId;
                lastCall = "cancel";
                return MAPPER.createObjectNode().put("status", "ANNULEE");
            }

            @Override
            public JsonNode capture(UUID merchantId, UUID id) {
                lastMerchant = merchantId;
                lastCall = "capture";
                return MAPPER.createObjectNode().put("status", "CAPTUREE");
            }

            @Override
            public JsonNode refund(UUID merchantId, UUID id, UUID refundId, long amountCents) {
                lastMerchant = merchantId;
                lastRefundId = refundId;
                lastAmount = amountCents;
                lastCall = "refund";
                return MAPPER.createObjectNode().put("status", "DONE");
            }
        }
    }
}
