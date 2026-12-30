package com.adwr.loan_service;

import com.adwr.loan_service.domain.Loan;
import com.adwr.loan_service.domain.OutboxStatus;
import com.adwr.loan_service.domain.TransactionStatus;
import com.adwr.loan_service.repository.LoanRepository;
import com.adwr.loan_service.repository.OutboxEventRepository;
import com.adwr.loan_service.repository.TransactionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "spring.task.scheduling.enabled=false")
class LoanConcurencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldAcceptDisbursementAndPersistAllChangesInDatabase() throws Exception {
        String txId = UUID.randomUUID().toString();
        String jsonBody = """
                {
                    "accountId": 1,
                    "withdrawAmount": 200.00
                }
                """;

        mockMvc.perform(post("/api/loans/1/disburse")
                .header("Idempotency-Key", txId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody))
                .andExpect(status().is2xxSuccessful());

        entityManager.flush();
        entityManager.clear();

        Loan loan = loanRepository.findById(1L).orElseThrow();
        assertEquals(0, new BigDecimal("200.00").compareTo(loan.getReservedLimit()));

        var transaction = transactionRepository.findByTransactionId(txId).orElseThrow();
        assertEquals(TransactionStatus.PENDING, transaction.getStatus());
        assertEquals(0, new BigDecimal("200.00").compareTo(transaction.getAmount()));

        var outboxEvents = outboxEventRepository.findAll();
        assertEquals(1, outboxEvents.size());
        assertEquals(1L, outboxEvents.getFirst().getLoanId());
        assertEquals(OutboxStatus.NEW, outboxEvents.getFirst().getStatus());
        assertTrue(outboxEvents.getFirst().getPayload().contains(txId));
    }
}
