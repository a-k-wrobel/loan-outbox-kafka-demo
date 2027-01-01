package com.adwr.loan_service.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;

import com.adwr.loan_service.error.ValidationException;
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
    void throwsValidationExceptionForInvalidResult() throws Exception {
        var objectMapper = JsonMapper.builder().build();
        var loanService = mock(LoanService.class);
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var listener = new DisbursementResultListener(
                    objectMapper, validatorFactory.getValidator(), loanService);
            var event = new DisbursementResultEvent(" ", -1L, false, "transfer rejected");

            var exception = assertThrows(
                    ValidationException.class,
                    () -> listener.onDisbursementResult("42", objectMapper.writeValueAsString(event)));

            assertEquals(event, exception.getEvent());
            verifyNoInteractions(loanService);
        }
    }

    @Test
    void throwsValidationExceptionWhenSuccessFlagIsMissing() {
        var objectMapper = JsonMapper.builder().build();
        var loanService = mock(LoanService.class);
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var listener = new DisbursementResultListener(
                    objectMapper, validatorFactory.getValidator(), loanService);

            var exception = assertThrows(
                    ValidationException.class,
                    () -> listener.onDisbursementResult(
                            "42",
                            """
                            {"transactionId":"tx-1","loanId":42}
                            """));

            assertNull(exception.getEvent().success());
            verifyNoInteractions(loanService);
        }
    }
}
