package com.adwr.loan_service.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;

import com.adwr.loan_service.domain.OutboxEvent;
import com.adwr.loan_service.domain.Transaction;
import com.adwr.loan_service.domain.TransactionStatus;
import com.adwr.loan_service.dto.Disburse;
import com.adwr.loan_service.error.InvalidResourceException;
import com.adwr.loan_service.event.DisbursementRequestedEvent;
import com.adwr.loan_service.repository.BankAccountRepository;
import com.adwr.loan_service.repository.LoanRepository;
import com.adwr.loan_service.repository.OutboxEventRepository;
import com.adwr.loan_service.repository.TransactionRepository;

import jakarta.transaction.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class LoanService {

    private final BankAccountRepository bankAccountRepository;
    private final LoanRepository loanPaymentRepository;
    private final TransactionRepository transactionRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public LoanService(BankAccountRepository bankAccountRepository, LoanRepository loanPaymentRepository,
            TransactionRepository transactionRepository, OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.bankAccountRepository = bankAccountRepository;
        this.loanPaymentRepository = loanPaymentRepository;
        this.transactionRepository = transactionRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void disburse(Disburse disburse) {
        if (disburse.withdrawAmount() == null || disburse.withdrawAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidResourceException("Invalid amount.");
        }
        bankAccountRepository.findById(disburse.accountId()).orElseThrow(() -> new InvalidResourceException("An Account Information not availiable."));
        if (returnIfDuplicate(disburse)) {
            return;
        }
        var loan = loanPaymentRepository.findByIdWithLock(disburse.loanId()).orElseThrow(() -> new InvalidResourceException("Loan Error."));
        if (returnIfDuplicate(disburse)) {
            return;
        }
        if (!disburse.accountId().equals(loan.getBankAccount().getId())) {
            throw new InvalidResourceException("Access Exception");
        }

        var availableLimitWithReservation = loan.getAvailableLimit().subtract(loan.getReservedLimit());
        if ((availableLimitWithReservation).compareTo(disburse.withdrawAmount()) < 0) {
            throw new InvalidResourceException("Operation cannot be proceed due to invalid amount values.");
        }
        transactionRepository.save(new Transaction(disburse.transactionId(), loan, disburse.withdrawAmount(), TransactionStatus.PENDING));
        loan.setReservedLimit(loan.getReservedLimit().add(disburse.withdrawAmount()));

        var payload = createPayload(disburse);
        outboxEventRepository.save(new OutboxEvent(loan.getId(), payload));

    }

    private boolean returnIfDuplicate(Disburse request) {
        return transactionRepository.findByTransactionId(request.transactionId())
                .map(existing -> {
                    boolean sameRequest
                            = existing.getLoan().getId().equals(request.loanId())
                            && existing.getLoan().getBankAccount().getId().equals(request.accountId())
                            && existing.getAmount().compareTo(request.withdrawAmount()) == 0;

                    if (!sameRequest) {
                        throw new InvalidResourceException(
                                "Idempotency key was already used for a different request.");
                    }
                    return true;
                })
                .orElse(false);
    }

    private String createPayload(Disburse disburse) {
        try {
            return objectMapper.writeValueAsString(new DisbursementRequestedEvent(disburse.transactionId(), disburse.loanId(), disburse.withdrawAmount()));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot create payload.");
        }
    }
}
