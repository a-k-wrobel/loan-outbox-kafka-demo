package com.adwr.loan_service.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.adwr.loan_service.domain.Loan;
import com.adwr.loan_service.domain.OutboxEvent;
import com.adwr.loan_service.domain.Transaction;
import com.adwr.loan_service.domain.TransactionStatus;
import com.adwr.loan_service.dto.Disburse;
import com.adwr.loan_service.error.InvalidResourceException;
import com.adwr.loan_service.event.DisbursementRequestedEvent;
import com.adwr.loan_service.event.DisbursementResultEvent;
import com.adwr.loan_service.repository.BankAccountRepository;
import com.adwr.loan_service.repository.LoanRepository;
import com.adwr.loan_service.repository.OutboxEventRepository;
import com.adwr.loan_service.repository.TransactionRepository;

import jakarta.transaction.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class LoanService {

    private static final Logger log = LoggerFactory.getLogger(LoanService.class);

    private final BankAccountRepository bankAccountRepository;
    private final LoanRepository loanRepository;
    private final TransactionRepository transactionRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public LoanService(BankAccountRepository bankAccountRepository, LoanRepository loanPaymentRepository,
            TransactionRepository transactionRepository, OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper) {
        this.bankAccountRepository = bankAccountRepository;
        this.loanRepository = loanPaymentRepository;
        this.transactionRepository = transactionRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void disburse(Disburse disburse) {
        transactionRepository.lockIdempotencyKey(disburse.transactionId());
        if (returnIfDuplicate(disburse)) {
            log.info("Ignored duplicate disbursement: transactionId={}, loanId={}",
                    disburse.transactionId(), disburse.loanId());
            return;
        }
        bankAccountRepository.findById(disburse.accountId()).orElseThrow(() -> new InvalidResourceException("An Account Information not availiable."));
        var loan = loanRepository.findByIdWithLock(disburse.loanId()).orElseThrow(() -> new InvalidResourceException("Loan Error."));
        if (!disburse.accountId().equals(loan.getBankAccount().getId())) {
            log.warn("Rejected disbursement: transactionId={}, loanId={}, reason=account mismatch",
                    disburse.transactionId(), disburse.loanId());
            throw new InvalidResourceException("Access Exception");
        }

        var availableLimitWithReservation = loan.getAvailableLimit().subtract(loan.getReservedLimit());
        if ((availableLimitWithReservation).compareTo(disburse.withdrawAmount()) < 0) {
            log.warn("Rejected disbursement: transactionId={}, loanId={}, amount={}, reason=insufficient limit",
                    disburse.transactionId(), disburse.loanId(), disburse.withdrawAmount());
            throw new InvalidResourceException("Operation cannot be proceed due to invalid amount values.");
        }
        transactionRepository.save(new Transaction(disburse.transactionId(), loan, disburse.withdrawAmount(), TransactionStatus.PENDING));
        loan.setReservedLimit(loan.getReservedLimit().add(disburse.withdrawAmount()));

        var payload = createPayload(disburse);
        outboxEventRepository.save(new OutboxEvent(loan.getId(), payload));
        log.info("Created pending transaction and outbox event: transactionId={}, loanId={}, amount={}",
                disburse.transactionId(), disburse.loanId(), disburse.withdrawAmount());

    }

    @Transactional
    public void processDisbursementResult(DisbursementResultEvent event) {
        var transaction = transactionRepository.findByTransactionIdWithLock(event.transactionId()).orElseThrow(() -> new InvalidResourceException("Transaction Error."));
        var loan = loanRepository.findByIdWithLock(event.loanId()).orElseThrow(() -> new InvalidResourceException("Loan Error."));
        validateTransactionBelongsToLoan(transaction, loan);
        if (TransactionStatus.PENDING.equals(transaction.getStatus())) {
            transaction.setStatus(TransactionStatus.CLOSED);
            var bankAccount = bankAccountRepository.findByIdWithLock(loan.getBankAccount().getId())
                    .orElseThrow(() -> new InvalidResourceException("Account Error."));
            bankAccount.setBalance(bankAccount.getBalance().add(transaction.getAmount()));
            loan.setReservedLimit(loan.getReservedLimit().subtract(transaction.getAmount()));
            loan.setAvailableLimit(loan.getAvailableLimit().subtract(transaction.getAmount()));
            loan.setDisbursedAmount(loan.getDisbursedAmount().add(transaction.getAmount()));
        }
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
            return objectMapper.writeValueAsString(new DisbursementRequestedEvent(disburse.transactionId(), disburse.loanId(), disburse.accountId(), disburse.withdrawAmount()));
        } catch (Exception e) {
            log.error("Cannot create outbox payload: transactionId={}, loanId={}",
                    disburse.transactionId(), disburse.loanId(), e);
            throw new IllegalStateException("Cannot create payload.");
        }
    }

    @Transactional
    public void rejectTransaction(DisbursementResultEvent event) {
        var transaction = transactionRepository.findByTransactionIdWithLock(event.transactionId()).orElseThrow(() -> new InvalidResourceException("Transaction Error."));
        var loan = loanRepository.findByIdWithLock(event.loanId()).orElseThrow(() -> new InvalidResourceException("Loan Error."));
        validateTransactionBelongsToLoan(transaction, loan);
        if (TransactionStatus.PENDING.equals(transaction.getStatus())) {
            transaction.setStatus(TransactionStatus.COMPENSATED);
            loan.setReservedLimit(loan.getReservedLimit().subtract(transaction.getAmount()));
        }

    }

    private void validateTransactionBelongsToLoan(Transaction transaction, Loan loan) {
        if (!transaction.getLoan().getId().equals(loan.getId())) {
            throw new InvalidResourceException("Transaction does not belong to loan.");
        }
    }
}
