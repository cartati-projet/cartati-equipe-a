package com.bankati.acquirer.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankati.acquirer.domain.Payment;
import com.bankati.acquirer.domain.PaymentStatus;

import jakarta.persistence.LockModeType;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /** Verrou en écriture : deux remboursements ou deux réponses simultanées ne se croisent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> lockById(@Param("id") UUID id);

    /** Paiements dont le réseau n'a jamais répondu (hors attente d'un code OTP). */
    @Query("select p.id from Payment p where p.status = :status and p.otpRequired = false and p.updatedAt < :before order by p.updatedAt")
    List<UUID> findWithoutAnswer(@Param("status") PaymentStatus status, @Param("before") Instant before);

    /** Paiements autorisés dont la capture automatique n'a pas abouti. */
    @Query("select p.id from Payment p where p.status = :status and p.autoCapture = true and p.updatedAt < :before order by p.updatedAt")
    List<UUID> findAuthorizedToCapture(@Param("status") PaymentStatus status, @Param("before") Instant before);
}
