package com.bankati.merchant.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.merchant.domain.MerchantTransaction;
import com.bankati.merchant.dto.DailyStatement;
import com.bankati.merchant.dto.PageView;
import com.bankati.merchant.dto.TransactionView;
import com.bankati.merchant.exception.Errors;
import com.bankati.merchant.repository.MerchantTransactionRepository;

@Service
public class MerchantQueryService {

    static final Set<String> STATUSES = Set.of("EN_ATTENTE", "AUTORISEE", "REFUSEE", "ANNULEE", "CAPTUREE", "REMBOURSEE");
    private static final Instant MIN = Instant.parse("2000-01-01T00:00:00Z");
    private static final Instant MAX = Instant.parse("2100-01-01T00:00:00Z");

    private final MerchantTransactionRepository repository;

    public MerchantQueryService(MerchantTransactionRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PageView<TransactionView> list(UUID merchant, LocalDate from, LocalDate to, String status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw Errors.validation("page >= 0 et 1 <= size <= 100");
        }
        Instant start = from == null ? MIN : from.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant end = to == null ? MAX : to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        if (!end.isAfter(start)) {
            throw Errors.validation("La date de fin doit suivre la date de début");
        }
        PageRequest pageable = PageRequest.of(page, size);
        if (status == null || status.isBlank()) {
            return PageView.of(repository.search(merchant, start, end, pageable), TransactionView::from);
        }
        if (!STATUSES.contains(status)) {
            throw Errors.validation("Statut inconnu : " + status);
        }
        return PageView.of(repository.searchByStatus(merchant, status, start, end, pageable), TransactionView::from);
    }

    @Transactional(readOnly = true)
    public TransactionView get(UUID merchant, UUID id) {
        return repository.findById(id).filter(t -> t.getMerchantId().equals(merchant)).map(TransactionView::from)
                .orElseThrow(Errors::transactionNotFound);
    }

    /** Relevé : calculé à la demande à partir de la copie de lecture, donc toujours cohérent avec la liste. */
    @Transactional(readOnly = true)
    public DailyStatement daily(UUID merchant, LocalDate date) {
        if (date == null) {
            throw Errors.validation("Le paramètre date est obligatoire (AAAA-MM-JJ)");
        }
        Instant start = date.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant end = date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String s : new String[] {"EN_ATTENTE", "AUTORISEE", "REFUSEE", "ANNULEE", "CAPTUREE", "REMBOURSEE"}) {
            counts.put(s, 0L);
        }
        long captured = 0;
        long refunded = 0;
        long total = 0;
        String currency = "MAD";
        for (MerchantTransaction t : repository.forDay(merchant, start, end)) {
            total++;
            currency = t.getCurrency();
            counts.merge(t.getStatus(), 1L, Long::sum);
            if (t.getStatus().equals("CAPTUREE") || t.getStatus().equals("REMBOURSEE")) {
                captured += t.getAmountCents();
                refunded += t.getRefundedCents();
            }
        }
        return new DailyStatement(date, currency, total, counts, captured, refunded, captured - refunded);
    }
}
