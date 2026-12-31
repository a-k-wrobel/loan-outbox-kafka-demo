package com.adwr.loan_service.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.adwr.loan_service.domain.BankAccount;
import com.adwr.loan_service.domain.Loan;
import com.adwr.loan_service.domain.Transaction;
import com.adwr.loan_service.domain.TransactionStatus;
import com.adwr.loan_service.error.InvalidResourceException;
import com.adwr.loan_service.event.DisbursementResultEvent;
import com.adwr.loan_service.repository.BankAccountRepository;
import com.adwr.loan_service.repository.LoanRepository;
import com.adwr.loan_service.repository.OutboxEventRepository;
import com.adwr.loan_service.repository.TransactionRepository;

import tools.jackson.databind.json.JsonMapper;

class LoanServiceResultTest {

    @Test
    void successfulResultMovesAmountFromAvailableAndReservedToDisbursed() {
        var bankAccountRepository = mock(BankAccountRepository.class);
        var loanRepository = mock(LoanRepository.class);
        var transactionRepository = mock(TransactionRepository.class);
        var bankAccount = mock(BankAccount.class);
        var loan = mock(Loan.class);
        var transaction = mock(Transaction.class);
        when(transactionRepository.findByTransactionIdWithLock("tx-1"))
                .thenReturn(Optional.of(transaction));
        when(loanRepository.findByIdWithLock(8L)).thenReturn(Optional.of(loan));
        when(transaction.getLoan()).thenReturn(loan);
        when(transaction.getStatus()).thenReturn(TransactionStatus.PENDING);
        when(transaction.getAmount()).thenReturn(new BigDecimal("100.00"));
        when(loan.getId()).thenReturn(8L);
        when(loan.getBankAccount()).thenReturn(bankAccount);
        when(loan.getAvailableLimit()).thenReturn(new BigDecimal("500.00"));
        when(loan.getReservedLimit()).thenReturn(new BigDecimal("100.00"));
        when(loan.getDisbursedAmount()).thenReturn(new BigDecimal("200.00"));
        when(bankAccount.getId()).thenReturn(3L);
        when(bankAccount.getBalance()).thenReturn(new BigDecimal("500.00"));
        when(bankAccountRepository.findByIdWithLock(3L)).thenReturn(Optional.of(bankAccount));
        var service = new LoanService(
                bankAccountRepository,
                loanRepository,
                transactionRepository,
                mock(OutboxEventRepository.class),
                JsonMapper.builder().build());

        service.processDisbursementResult(new DisbursementResultEvent("tx-1", 8L, true, null));

        verify(transaction).setStatus(TransactionStatus.CLOSED);
        verify(bankAccount).setBalance(new BigDecimal("600.00"));
        verify(loan).setAvailableLimit(new BigDecimal("400.00"));
        verify(loan).setReservedLimit(new BigDecimal("0.00"));
        verify(loan).setDisbursedAmount(new BigDecimal("300.00"));
    }

    @Test
    void rejectsResultWhoseTransactionBelongsToAnotherLoan() {
        var bankAccountRepository = mock(BankAccountRepository.class);
        var loanRepository = mock(LoanRepository.class);
        var transactionRepository = mock(TransactionRepository.class);
        var transaction = mock(Transaction.class);
        var transactionLoan = mock(Loan.class);
        var eventLoan = mock(Loan.class);
        when(transactionRepository.findByTransactionIdWithLock("tx-1"))
                .thenReturn(Optional.of(transaction));
        when(loanRepository.findByIdWithLock(8L)).thenReturn(Optional.of(eventLoan));
        when(transaction.getLoan()).thenReturn(transactionLoan);
        when(transactionLoan.getId()).thenReturn(7L);
        when(eventLoan.getId()).thenReturn(8L);
        var service = new LoanService(
                bankAccountRepository,
                loanRepository,
                transactionRepository,
                mock(OutboxEventRepository.class),
                JsonMapper.builder().build());
        var event = new DisbursementResultEvent("tx-1", 8L, true, null);

        assertThrows(InvalidResourceException.class, () -> service.processDisbursementResult(event));
        assertThrows(InvalidResourceException.class, () -> service.rejectTransaction(event));

        verifyNoInteractions(bankAccountRepository);
    }
}
