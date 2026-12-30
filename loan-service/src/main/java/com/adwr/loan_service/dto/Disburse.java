package com.adwr.loan_service.dto;

import java.math.BigDecimal;

public record Disburse(
        Long loanId,
        String transactionId,
        Long accountId,
        BigDecimal withdrawAmount
        ) {

}
