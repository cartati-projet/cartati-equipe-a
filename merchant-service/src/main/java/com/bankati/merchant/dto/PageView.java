package com.bankati.merchant.dto;

import java.util.List;

import org.springframework.data.domain.Page;

public record PageView<T>(List<T> items, int page, int size, long totalItems) {

    public static <S, T> PageView<T> of(Page<S> page, java.util.function.Function<S, T> mapper) {
        return new PageView<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements());
    }
}
