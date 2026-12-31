package com.bankati.merchant.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record RefundRequest(@NotNull @Min(1) Long amountCents) {
}
