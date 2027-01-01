package com.adwr.core_banking_simulator.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.adwr.core_banking_simulator.error.ValidationException;
import com.adwr.core_banking_simulator.event.DisbursementRequestedEvent;
import com.adwr.core_banking_simulator.service.CoreBankingService;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import tools.jackson.databind.json.JsonMapper;

class DisbursementListenerTest {

    @Test
    void validationFailuresAreThrownSoTheyCanReachDlt() throws Exception {
        var objectMapper = JsonMapper.builder().build();
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = validatorFactory.getValidator();
            var event = new DisbursementRequestedEvent("tx-42", 42L, 7L, BigDecimal.ZERO);
            var coreBankingService = mock(CoreBankingService.class);
            var listener = new DisbursementListener(objectMapper, validator, coreBankingService);

            var exception = assertThrows(
                    ValidationException.class,
                    () -> listener.onDisbursementRequested("42", objectMapper.writeValueAsString(event)));
            assertEquals(event, exception.getEvent());
            verifyNoInteractions(coreBankingService);
        }
    }

    @Test
    void deadLetterValidationFailureQueuesCorrelatedRejectResult() throws Exception {
        var objectMapper = JsonMapper.builder().build();
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var validator = validatorFactory.getValidator();
            var event = new DisbursementRequestedEvent("tx-42", 42L, 7L, BigDecimal.ZERO);
            var coreBankingService = mock(CoreBankingService.class);
            var listener = new DisbursementListener(objectMapper, validator, coreBankingService);

            listener.onDisbursementDeadLetter("42", objectMapper.writeValueAsString(event));

            verify(coreBankingService).rejectDisbursementAfterRetries(
                    eq("tx-42"), eq(42L), argThat(reason -> reason.contains("amount")));
        }
    }

    @Test
    void deadLetterAfterProcessingRetriesQueuesRejectResult() throws Exception {
        var objectMapper = JsonMapper.builder().build();
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var event = new DisbursementRequestedEvent("tx-42", 42L, 7L, BigDecimal.TEN);
            var coreBankingService = mock(CoreBankingService.class);
            var listener = new DisbursementListener(
                    objectMapper, validatorFactory.getValidator(), coreBankingService);

            listener.onDisbursementDeadLetter("42", objectMapper.writeValueAsString(event));

            verify(coreBankingService).rejectDisbursementAfterRetries(
                    "tx-42", 42L, "Disbursement processing failed after retries.");
        }
    }

    @Test
    void deadLetterWithUnparseableEventFieldsQueuesRejectWhenIdsAreAvailable() {
        var objectMapper = JsonMapper.builder().build();
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var coreBankingService = mock(CoreBankingService.class);
            var listener = new DisbursementListener(
                    objectMapper, validatorFactory.getValidator(), coreBankingService);

            listener.onDisbursementDeadLetter(
                    "42",
                    """
                    {"transactionId":"tx-42","loanId":42,"bankAccountId":7,"amount":"not-a-number"}
                    """);

            verify(coreBankingService).rejectDisbursementAfterRetries(
                    "tx-42", 42L, "Disbursement payload could not be deserialized.");
        }
    }

    @Test
    void deadLetterForMalformedPayloadCannotBeCorrelated() {
        var objectMapper = JsonMapper.builder().build();
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var coreBankingService = mock(CoreBankingService.class);
            var listener = new DisbursementListener(
                    objectMapper, validatorFactory.getValidator(), coreBankingService);

            listener.onDisbursementDeadLetter("42", "{malformed");

            verifyNoInteractions(coreBankingService);
        }
    }
}
