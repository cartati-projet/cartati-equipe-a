package com.bankati.merchant.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.merchant.domain.MerchantTransaction;
import com.bankati.merchant.domain.PaymentEvent;
import com.bankati.merchant.repository.MerchantTransactionRepository;

/** Met à jour la copie de lecture. Idempotent : un événement rejoué ou arrivé en retard est ignoré. */
@Service
public class TransactionProjection {

    private static final Logger log = LoggerFactory.getLogger(TransactionProjection.class);

    private final MerchantTransactionRepository repository;

    public TransactionProjection(MerchantTransactionRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public boolean apply(PaymentEvent event) {
        MerchantTransaction tx = repository.findById(event.transactionId())
                .orElseGet(() -> new MerchantTransaction(event.transactionId()));
        boolean changed = tx.apply(event);
        if (changed) {
            repository.save(tx);
            log.debug("Transaction {} -> {} (révision {})", event.transactionId(), event.status(), event.revision());
        }
        return changed;
    }
}
