package com.adwr.loan_service.dto;

import java.math.BigDecimal;

public record DisburseRequest(
        Long accountId,
        BigDecimal withrawAmount
        ) {

}
