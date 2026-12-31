package com.adwr.loan_service.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DisbursementResultEvent(
        @NotBlank
        String transactionId,
        @NotNull
        @Positive
        Long loanId,
        @NotNull
        Boolean success,
        String failureReason
        ) {}
