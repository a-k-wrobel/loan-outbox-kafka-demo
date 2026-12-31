package com.adwr.loan_service;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.transaction.annotation.Transactional;

import com.adwr.loan_service.domain.Loan;
import com.adwr.loan_service.domain.OutboxEvent;
import com.adwr.loan_service.domain.OutboxStatus;
import com.adwr.loan_service.domain.TransactionStatus;
import com.adwr.loan_service.event.DisbursementRequestedEvent;
import com.adwr.loan_service.event.DisbursementResultEvent;
import com.adwr.loan_service.repository.BankAccountRepository;
import com.adwr.loan_service.repository.LoanRepository;
import com.adwr.loan_service.repository.OutboxEventRepository;
import com.adwr.loan_service.repository.TransactionRepository;
import com.adwr.loan_service.service.LoanService;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "spring.task.scheduling.enabled=false")
class LoanAcceptanceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private LoanService loanService;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldAcceptDisbursementAndPersistAllChangesInDatabase() throws Exception {
        String txId = UUID.randomUUID().toString();
        String jsonBody = """
                {
                    "accountId": 2,
                    "withdrawAmount": 200.00
                }
                """;

        mockMvc.perform(post("/api/loans/3/disburse")
                .header("Idempotency-Key", txId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(post("/api/loans/3/disburse")
                .header("Idempotency-Key", txId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody))
                .andExpect(status().is2xxSuccessful());

        entityManager.flush();
        entityManager.clear();

        Loan loan = loanRepository.findById(3L).orElseThrow();
        assertEquals(0, new BigDecimal("200.00").compareTo(loan.getReservedLimit()));

        var transaction = transactionRepository.findByTransactionId(txId).orElseThrow();
        assertEquals(TransactionStatus.PENDING, transaction.getStatus());
        assertEquals(0, new BigDecimal("200.00").compareTo(transaction.getAmount()));

        var outboxEvents = outboxEventRepository.findAll().stream()
                .filter(event -> event.getPayload().contains(txId))
                .toList();
        assertEquals(1, outboxEvents.size());
        assertEquals(3L, outboxEvents.getFirst().getLoanId());
        assertEquals(OutboxStatus.NEW, outboxEvents.getFirst().getStatus());
        var event = JsonMapper.builder().build()
                .readValue(outboxEvents.getFirst().getPayload(), DisbursementRequestedEvent.class);
        assertEquals(txId, event.transactionId());
        assertEquals(3L, event.loanId());
        assertEquals(2L, event.bankAccountId());
        assertEquals(0, new BigDecimal("200.00").compareTo(event.amount()));
    }

    @Test
    void shouldRejectMissingOrNonPositiveRequestValues() throws Exception {
        for (String jsonBody : List.of(
                """
                {"accountId": null, "withdrawAmount": 200.00}
                """,
                """
                {"accountId": 1, "withdrawAmount": null}
                """,
                """
                {"accountId": 1, "withdrawAmount": 0}
                """,
                """
                {"accountId": 1, "withdrawAmount": -1}
                """)) {
            mockMvc.perform(post("/api/loans/1/disburse")
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonBody))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void shouldRejectBlankIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/loans/1/disburse")
                .header("Idempotency-Key", "")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"accountId": 1, "withdrawAmount": 1}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldSettleSuccessfulDisbursementAndIgnoreDuplicateResult() throws Exception {
        String txId = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/loans/1/disburse")
                .header("Idempotency-Key", txId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"accountId": 1, "withdrawAmount": 100.00}
                        """))
                .andExpect(status().is2xxSuccessful());
        var result = new DisbursementResultEvent(txId, 1L, true, null);

        loanService.processDisbursementResult(result);
        loanService.processDisbursementResult(result);

        entityManager.flush();
        entityManager.clear();
        var loan = loanRepository.findById(1L).orElseThrow();
        var transaction = transactionRepository.findByTransactionId(txId).orElseThrow();
        var bankAccount = bankAccountRepository.findById(1L).orElseThrow();
        assertEquals(0, new BigDecimal("1000.00").compareTo(loan.getTotalCreditLimit()));
        assertEquals(0, new BigDecimal("900.00").compareTo(loan.getAvailableLimit()));
        assertEquals(0, BigDecimal.ZERO.compareTo(loan.getReservedLimit()));
        assertEquals(0, new BigDecimal("100.00").compareTo(loan.getDisbursedAmount()));
        assertEquals(0, new BigDecimal("5100.00").compareTo(bankAccount.getBalance()));
        assertEquals(TransactionStatus.CLOSED, transaction.getStatus());
    }

    @Test
    void shouldReleaseReservationWhenDisbursementFails() throws Exception {
        String txId = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/loans/1/disburse")
                .header("Idempotency-Key", txId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"accountId": 1, "withdrawAmount": 100.00}
                        """))
                .andExpect(status().is2xxSuccessful());

        loanService.rejectTransaction(new DisbursementResultEvent(txId, 1L, false, "transfer rejected"));

        entityManager.flush();
        entityManager.clear();
        var loan = loanRepository.findById(1L).orElseThrow();
        var transaction = transactionRepository.findByTransactionId(txId).orElseThrow();
        var bankAccount = bankAccountRepository.findById(1L).orElseThrow();
        assertEquals(0, new BigDecimal("1000.00").compareTo(loan.getAvailableLimit()));
        assertEquals(0, BigDecimal.ZERO.compareTo(loan.getReservedLimit()));
        assertEquals(0, BigDecimal.ZERO.compareTo(loan.getDisbursedAmount()));
        assertEquals(0, new BigDecimal("5000.00").compareTo(bankAccount.getBalance()));
        assertEquals(TransactionStatus.COMPENSATED, transaction.getStatus());
    }

    @Test
    void shouldRequeueOutboxEventsStuckInProcessingForMoreThanFiveMinutes() {
        OutboxEvent event = outboxEventRepository.save(new OutboxEvent(1L, "{}"));
        entityManager.flush();

        entityManager.createNativeQuery("""
                UPDATE loan_schema.outbox_events
                SET status = 'PROCESSING',
                    processing_started_at = CURRENT_TIMESTAMP - INTERVAL '6 minutes'
                WHERE id = :id
                """)
                .setParameter("id", event.getId())
                .executeUpdate();

        assertEquals(1, outboxEventRepository.requeueStaleProcessingEvents());

        entityManager.clear();
        OutboxEvent requeued = outboxEventRepository.findById(event.getId()).orElseThrow();
        assertEquals(OutboxStatus.NEW, requeued.getStatus());
        assertNull(requeued.getProcessingStartedAt());
    }
}
