package com.bankati.acquirer.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.acquirer.domain.OutboxEvent;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findTop100ByPublishedAtIsNullOrderById();
}
