package com.bankati.merchant.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankati.merchant.domain.MerchantTransaction;

public interface MerchantTransactionRepository extends JpaRepository<MerchantTransaction, UUID> {

    @Query("select t from MerchantTransaction t where t.merchantId = :merchant and t.createdAt >= :from and t.createdAt < :to order by t.createdAt desc, t.transactionId")
    Page<MerchantTransaction> search(@Param("merchant") UUID merchant, @Param("from") Instant from,
                                     @Param("to") Instant to, Pageable pageable);

    @Query("select t from MerchantTransaction t where t.merchantId = :merchant and t.status = :status and t.createdAt >= :from and t.createdAt < :to order by t.createdAt desc, t.transactionId")
    Page<MerchantTransaction> searchByStatus(@Param("merchant") UUID merchant, @Param("status") String status,
                                             @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query("select t from MerchantTransaction t where t.merchantId = :merchant and t.createdAt >= :from and t.createdAt < :to")
    List<MerchantTransaction> forDay(@Param("merchant") UUID merchant, @Param("from") Instant from, @Param("to") Instant to);
}
