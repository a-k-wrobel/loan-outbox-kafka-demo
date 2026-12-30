package com.adwr.loan_service.event;

public record DisbursementResultEvent(
        String transactionId,
        Long loanId,
        boolean success,
        String failureReason
        ) {}
