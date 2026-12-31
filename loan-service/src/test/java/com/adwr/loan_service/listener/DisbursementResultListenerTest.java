package com.adwr.loan_service.listener;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;

import com.adwr.loan_service.event.DisbursementResultEvent;
import com.adwr.loan_service.service.LoanService;

import jakarta.validation.Validation;
import tools.jackson.databind.json.JsonMapper;

class DisbursementResultListenerTest {

    @Test
    void forwardsDeserializedResultToLoanService() throws Exception {
        var objectMapper = JsonMapper.builder().build();
        var loanService = mock(LoanService.class);
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var listener = new DisbursementResultListener(
                    objectMapper, validatorFactory.getValidator(), loanService);
            var event = new DisbursementResultEvent("tx-1", 42L, true, null);

            listener.onDisbursementResult("42", objectMapper.writeValueAsString(event));

            verify(loanService).processDisbursementResult(event);
        }
    }

    @Test
    void rejectsInvalidResultWithoutCallingLoanService() throws Exception {
        var objectMapper = JsonMapper.builder().build();
        var loanService = mock(LoanService.class);
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var listener = new DisbursementResultListener(
                    objectMapper, validatorFactory.getValidator(), loanService);
            var event = new DisbursementResultEvent(" ", -1L, false, "transfer rejected");

            listener.onDisbursementResult("42", objectMapper.writeValueAsString(event));

            verifyNoInteractions(loanService);
        }
    }

    @Test
    void rejectsResultWithoutSuccessFlag() {
        var objectMapper = JsonMapper.builder().build();
        var loanService = mock(LoanService.class);
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var listener = new DisbursementResultListener(
                    objectMapper, validatorFactory.getValidator(), loanService);

            listener.onDisbursementResult(
                    "42",
                    """
                    {"transactionId":"tx-1","loanId":42}
                    """);

            verifyNoInteractions(loanService);
        }
    }
}
