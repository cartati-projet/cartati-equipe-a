package com.bankati.merchant.dto;

import java.time.LocalDate;
import java.util.Map;

/**
 * Relevé d'un jour UTC (jour de création des transactions). Les montants sont en centimes entiers :
 * capturedCents = encaissé, refundedCents = rendu, netCents = capturedCents - refundedCents.
 */
public record DailyStatement(LocalDate date, String currency, long transactionCount, Map<String, Long> countByStatus,
                             long capturedCents, long refundedCents, long netCents) {
}
