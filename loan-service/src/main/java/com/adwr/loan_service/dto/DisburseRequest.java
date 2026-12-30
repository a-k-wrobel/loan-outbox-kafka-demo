package com.adwr.loan_service.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DisburseRequest(
        @NotNull
        Long accountId,
        @NotNull @Positive
        BigDecimal withdrawAmount
        ) {

}
