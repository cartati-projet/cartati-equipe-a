package com.bankati.acquirer.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record OtpRequest(@NotNull @Pattern(regexp = "^[0-9]{6}$", message = "6 chiffres attendus") String otp) {

    @Override
    public String toString() {
        return "OtpRequest[***]";
    }
}
