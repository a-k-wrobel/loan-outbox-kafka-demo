package com.adwr.core_banking_simulator.event;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DisbursementRequestedEvent(
        @NotBlank
        String transactionId,
        @NotNull
        @Positive
        Long loanId,
        @NotNull
        Long bankAccountId,
        @NotNull
        @Positive
        BigDecimal amount
        ) {}
