package com.adwr.loan_service.service;

import java.math.BigDecimal;
import java.sql.PreparedStatement;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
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

    private static final Logger log = LoggerFactory.getLogger(LoanService.class);

    private final BankAccountRepository bankAccountRepository;
    private final LoanRepository loanPaymentRepository;
    private final TransactionRepository transactionRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;

    public LoanService(BankAccountRepository bankAccountRepository, LoanRepository loanPaymentRepository,
            TransactionRepository transactionRepository, OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper, JdbcTemplate jdbcTemplate) {
        this.bankAccountRepository = bankAccountRepository;
        this.loanPaymentRepository = loanPaymentRepository;
        this.transactionRepository = transactionRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void disburse(Disburse disburse) {
        if (disburse.transactionId() == null || disburse.transactionId().isBlank()) {
            throw new InvalidResourceException("Idempotency key is required.");
        }
        if (disburse.withdrawAmount() == null || disburse.withdrawAmount().compareTo(BigDecimal.ZERO) <= 0) {
            log.warn("Rejected disbursement: transactionId={}, loanId={}, reason=invalid amount",
                    disburse.transactionId(), disburse.loanId());
            throw new InvalidResourceException("Invalid amount.");
        }
        lockIdempotencyKey(disburse.transactionId());
        if (returnIfDuplicate(disburse)) {
            log.info("Ignored duplicate disbursement: transactionId={}, loanId={}",
                    disburse.transactionId(), disburse.loanId());
            return;
        }
        bankAccountRepository.findById(disburse.accountId()).orElseThrow(() -> new InvalidResourceException("An Account Information not availiable."));
        var loan = loanPaymentRepository.findByIdWithLock(disburse.loanId()).orElseThrow(() -> new InvalidResourceException("Loan Error."));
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

    private void lockIdempotencyKey(String transactionId) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                statement.setString(1, transactionId);
                statement.execute();
            }
            return null;
        });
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
            log.error("Cannot create outbox payload: transactionId={}, loanId={}",
                    disburse.transactionId(), disburse.loanId(), e);
            throw new IllegalStateException("Cannot create payload.");
        }
    }
}
