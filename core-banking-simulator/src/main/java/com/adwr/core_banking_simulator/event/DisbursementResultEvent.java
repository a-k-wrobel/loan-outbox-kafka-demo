package com.adwr.core_banking_simulator.event;

public record DisbursementResultEvent(
        String transactionId,
        Long loanId,
        boolean success,
        String failureReason
        ) {}
