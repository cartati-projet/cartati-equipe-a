package com.bankati.acquirer.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankati.acquirer.domain.Refund;
import com.bankati.acquirer.domain.RefundStatus;

public interface RefundRepository extends JpaRepository<Refund, UUID> {

    List<Refund> findByPaymentIdOrderByCreatedAt(UUID paymentId);

    List<Refund> findByStatusOrderByCreatedAt(RefundStatus status);

    @Query("select coalesce(sum(r.amountCents), 0) from Refund r where r.paymentId = :paymentId and r.status <> com.bankati.acquirer.domain.RefundStatus.FAILED")
    long sumActive(@Param("paymentId") UUID paymentId);
}
