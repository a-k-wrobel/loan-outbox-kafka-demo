package com.adwr.core_banking_simulator.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adwr.core_banking_simulator.domain.AccountTransfer;
import com.adwr.core_banking_simulator.domain.OutboxEvent;
import com.adwr.core_banking_simulator.event.DisbursementRequestedEvent;
import com.adwr.core_banking_simulator.event.DisbursementResultEvent;
import com.adwr.core_banking_simulator.repository.AccountTransferRepository;
import com.adwr.core_banking_simulator.repository.OutboxEventRepository;

import tools.jackson.databind.ObjectMapper;

@Service
public class CoreBankingService {

    private static final Logger log = LoggerFactory.getLogger(CoreBankingService.class);

    private final AccountTransferRepository accountTransferRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public CoreBankingService(AccountTransferRepository accountTransferRepository,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper) {
        this.accountTransferRepository = accountTransferRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void processDisbursement(DisbursementRequestedEvent event) {
        accountTransferRepository.lockIdempotencyKey(event.transactionId());
        if (accountTransferRepository.findByTransactionId(event.transactionId()).isPresent()) {
            log.warn("Transaction already processed, request rejected");
            return;
        }

        accountTransferRepository.save(new AccountTransfer(event.transactionId(), event.bankAccountId(), event.amount()));
        var eventResult = new DisbursementResultEvent(event.transactionId(), event.loanId(), true, null);
        outboxEventRepository.save(new OutboxEvent(event.loanId(), objectMapper.writeValueAsString(eventResult)));

    }

    @Transactional
    public void rejectDisbursementAfterRetries(String transactionId, Long loanId, String failureReason) {
        accountTransferRepository.lockIdempotencyKey(transactionId);
        if (accountTransferRepository.findByTransactionId(transactionId).isPresent()) {
            log.warn("Not rejecting dead-lettered disbursement because transfer already exists: transactionId={}",
                    transactionId);
            return;
        }

        if (outboxEventRepository.existsFailureResult(transactionId)) {
            log.info("Failure result already queued for dead-lettered disbursement: transactionId={}", transactionId);
            return;
        }

        var eventResult = new DisbursementResultEvent(transactionId, loanId, false, failureReason);
        outboxEventRepository.save(new OutboxEvent(loanId, objectMapper.writeValueAsString(eventResult)));
        log.warn("Queued failure result for dead-lettered disbursement: transactionId={}, loanId={}",
                transactionId, loanId);
    }

}
