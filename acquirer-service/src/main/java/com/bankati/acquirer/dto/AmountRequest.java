package com.bankati.acquirer.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AmountRequest(@NotNull @Min(1) Long amountCents) {
}
