package com.adwr.loan_service.event;

import java.math.BigDecimal;

public record DisbursementRequestedEvent(
        String transactionId,
        Long loanId,
        BigDecimal amount
        ) {}
