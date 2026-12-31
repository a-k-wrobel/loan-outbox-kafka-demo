package com.adwr.core_banking_simulator.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.adwr.core_banking_simulator.domain.OutboxEvent;
import com.adwr.core_banking_simulator.event.DisbursementRequestedEvent;
import com.adwr.core_banking_simulator.event.DisbursementResultEvent;
import com.adwr.core_banking_simulator.repository.OutboxEventRepository;
import com.adwr.core_banking_simulator.service.CoreBankingService;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import tools.jackson.databind.json.JsonMapper;

class DisbursementListenerTest {

    @Test
    void validationFailuresAreIncludedInResultEvent() throws Exception {
        var objectMapper = JsonMapper.builder().build();
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = validatorFactory.getValidator();
            var event = new DisbursementRequestedEvent(null, 42L, 7L, BigDecimal.ZERO);
            var outboxEventRepository = mock(OutboxEventRepository.class);
            var coreBankingService = mock(CoreBankingService.class);
            var listener = new DisbursementListener(
                    objectMapper, validator, coreBankingService, outboxEventRepository);

            listener.onDisbursementRequested("42", objectMapper.writeValueAsString(event));

            var savedOutboxEvent = ArgumentCaptor.forClass(OutboxEvent.class);
            verify(outboxEventRepository).save(savedOutboxEvent.capture());
            var result = objectMapper.readValue(savedOutboxEvent.getValue().getPayload(), DisbursementResultEvent.class);
            assertEquals(false, result.success());
            assertTrue(result.failureReason().startsWith("amount: "));
            assertTrue(result.failureReason().contains("; transactionId: "));
            assertTrue(result.failureReason().length() > "amount: ; transactionId: ".length());
            verify(coreBankingService, never()).processDisbursement(any(DisbursementRequestedEvent.class));
        }
    }
}
