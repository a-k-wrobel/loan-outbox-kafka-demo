package com.adwr.core_banking_simulator.service;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.adwr.core_banking_simulator.domain.AccountTransfer;
import com.adwr.core_banking_simulator.event.DisbursementRequestedEvent;
import com.adwr.core_banking_simulator.repository.AccountTransferRepository;
import com.adwr.core_banking_simulator.repository.OutboxEventRepository;

import tools.jackson.databind.ObjectMapper;

class CoreBankingServiceTest {

    @Test
    void locksIdempotencyKeyBeforeCheckingForExistingTransfer() {
        var accountTransferRepository = mock(AccountTransferRepository.class);
        var outboxEventRepository = mock(OutboxEventRepository.class);
        var objectMapper = mock(ObjectMapper.class);
        var event = new DisbursementRequestedEvent("tx-1", 1L, 7L, new BigDecimal("10.00"));
        when(accountTransferRepository.findByTransactionId("tx-1"))
                .thenReturn(Optional.of(new AccountTransfer("tx-1", 7L, new BigDecimal("10.00"))));
        var service = new CoreBankingService(accountTransferRepository, outboxEventRepository, objectMapper);

        service.processDisbursement(event);

        InOrder inOrder = inOrder(accountTransferRepository);
        inOrder.verify(accountTransferRepository).lockIdempotencyKey("tx-1");
        inOrder.verify(accountTransferRepository).findByTransactionId("tx-1");
        verify(accountTransferRepository, never()).save(org.mockito.ArgumentMatchers.any(AccountTransfer.class));
        verify(outboxEventRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
