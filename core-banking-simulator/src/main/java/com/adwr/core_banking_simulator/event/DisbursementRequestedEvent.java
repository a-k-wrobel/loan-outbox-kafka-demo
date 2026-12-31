package com.adwr.core_banking_simulator.event;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DisbursementRequestedEvent(
        @NotNull
        String transactionId,
        @NotNull
        Long loanId,
        @NotNull
        Long bankAccountId,
        @NotNull
        @Positive
        BigDecimal amount
        ) {}
